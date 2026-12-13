package com.proof.posting.service;

import java.util.Locale;

import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.file.FileStorage;
import com.proof.global.security.LoginUser;
import com.proof.posting.entity.Posting;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.repository.PostingRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PostingOriginalService {

    private final PostingRepository postingRepository;
    private final FileStorage storage;

    public record OriginalFile(
            Resource resource,
            String fileName,
            MediaType contentType) {
    }

    // 지원자 화면에는 게시 중인 공고의 원본을 제공한다.
    @Transactional(readOnly = true)
    public OriginalFile getPublishedOriginal(Long postingId) {
        Posting posting = postingRepository
                .findByIdAndStatus(postingId, PostingStatus.OPEN)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

        return readOriginal(posting);
    }

    // 기업 담당자는 자기 기업이 소유한 공고의 원본을 조회할 수 있다.
    @Transactional(readOnly = true)
    public OriginalFile getCompanyOriginal(LoginUser me, Long postingId) {
        if (me == null) {
            throw new ProofException(ErrorCode.UNAUTHORIZED);
        }
        if (me.companyId() == null || !me.isCompanyOf(me.companyId())) {
            throw new ProofException(ErrorCode.FORBIDDEN);
        }

        Posting posting = postingRepository
                .findByIdAndCompany_Id(postingId, me.companyId())
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

        return readOriginal(posting);
    }

    private OriginalFile readOriginal(Posting posting) {
        String key = posting.getOriginalFileKey();
        if (!StringUtils.hasText(key)) {
            throw new ProofException(ErrorCode.NOT_FOUND, "첨부한 공고 원본이 없어요.");
        }

        Resource resource = storage.read(key);
        if (!resource.exists() || !resource.isReadable()) {
            throw new ProofException(ErrorCode.NOT_FOUND, "공고 원본 파일을 찾을 수 없어요.");
        }

        String fileName = posting.getOriginalFileName();
        if (!StringUtils.hasText(fileName)) {
            fileName = StringUtils.getFilename(key);
        }
        if (!StringUtils.hasText(fileName)) {
            fileName = "posting-original";
        }

        return new OriginalFile(resource, fileName, resolveContentType(posting.getOriginalFileContentType(), key));
    }

    private MediaType resolveContentType(String contentType, String key) {
        if (StringUtils.hasText(contentType)) {
            return switch (contentType) {
                case "application/pdf" -> MediaType.APPLICATION_PDF;
                case "image/png" -> MediaType.IMAGE_PNG;
                case "image/jpeg" -> MediaType.IMAGE_JPEG;
                default -> throw new ProofException(
                        ErrorCode.INVALID_FILE_TYPE, "표시할 수 없는 공고 파일 형식이에요.");
            };
        }

        // 파일 형식 컬럼이 비어 있는 기존 공고는 저장 키의 확장자로 판단한다.
        String extension = StringUtils.getFilenameExtension(key);
        return switch (extension == null ? "" : extension.toLowerCase(Locale.ROOT)) {
            case "pdf" -> MediaType.APPLICATION_PDF;
            case "png" -> MediaType.IMAGE_PNG;
            case "jpg", "jpeg" -> MediaType.IMAGE_JPEG;
            default -> throw new ProofException(
                    ErrorCode.INVALID_FILE_TYPE, "공고 파일 형식을 확인할 수 없어요.");
        };
    }
}