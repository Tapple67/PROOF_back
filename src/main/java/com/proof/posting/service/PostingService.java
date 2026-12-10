package com.proof.posting.service;

import java.util.List;
import java.util.Objects;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.proof.company.entity.Company;
import com.proof.global.common.ApiResponse;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.security.LoginUser;
import com.proof.posting.dto.PostingCreateRequest;
import com.proof.posting.dto.PostingDetailResponse;
import com.proof.posting.dto.PostingUpdateRequest;
import com.proof.posting.dto.RequirementResponse;
import com.proof.posting.dto.WorkPostingData;
import com.proof.posting.entity.CollectSource;
import com.proof.posting.entity.Posting;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.repository.PostingRepository;
import com.proof.posting.repository.RequirementRepository;
import com.proof.user.entity.User;
import com.proof.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service 
@RequiredArgsConstructor 
public class PostingService {
    private final PostingRepository postingRepository;
    private final UserRepository userRepository;
    private final RequirementRepository requirementRepository;

    // 공고 등록: 로그인 담당자의 소속 기업으로 임시 저장하거나 게시
    @Transactional
    public Long create(LoginUser me, PostingCreateRequest request) {
        Company company = requireCompany(me);

        PostingStatus status = request.getStatus();
        if (status != PostingStatus.DRAFT && status != PostingStatus.OPEN) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED,
                    ErrorCode.VALIDATION_FAILED.getMessage(),
                    List.of(new ApiResponse.FieldErrorDetail(
                            "status", "DRAFT 또는 OPEN을 입력해 주세요.")));
        }
        return postingRepository.insertManual(company, request);
    }

    // 공고 목록: 게시 중인 공고의 ID, 공고명, 기업명을 반환
    @Transactional(readOnly = true)
    public List<PostingDetailResponse> list() {
        return postingRepository.findAllByStatus(PostingStatus.OPEN)
                .stream()
                .map(PostingDetailResponse::from)
                .toList();
    }

    // 공고 상세: 게시 중인 공고와 현재 버전에 속한 요건을 함께 반환
    @Transactional(readOnly = true)
    public PostingDetailResponse detail(Long postingId) {
        Posting posting = postingRepository.findByIdAndStatus(postingId, PostingStatus.OPEN)
                .orElseThrow(() -> new ProofException(
                        ErrorCode.NOT_FOUND,
                        ErrorCode.NOT_FOUND.getMessage(),
                        List.of()));

        List<RequirementResponse> requirements = requirementRepository
                .findAllByPosting_IdAndPostingVersion(
                        posting.getId(), posting.getCurrentVersion())
                .stream()
                .map(RequirementResponse::from)
                .toList();
        return PostingDetailResponse.from(posting, requirements);
    }

    // 공고 수정: 자사 공고인지 확인하고 같은 공고 ID의 내용을 변경
    @Transactional
    public Long update(LoginUser me, Long postingId, PostingUpdateRequest request) {
        Posting posting = requireOwnedPosting(me, postingId);

        // 현재 상태를 유지하거나 임시 저장한 공고를 게시 가능
        PostingStatus currentStatus = posting.getStatus();
        PostingStatus requestedStatus = request.getStatus();

        if (requestedStatus != currentStatus
                && !(currentStatus == PostingStatus.DRAFT
                        && requestedStatus == PostingStatus.OPEN)) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED,
                    ErrorCode.VALIDATION_FAILED.getMessage(),
                    List.of(new ApiResponse.FieldErrorDetail(
                            "status", "상태 변경은 임시 저장된 공고를 게시할 때만 가능합니다.")));
        }

        postingRepository.updateOwnedPosting(
                posting.getId(),
                posting.getCompany().getId(),
                request,
                requestedStatus.name());
        return postingId;
    }

    // 로그인한 기업 담당자의 토큰 정보와 DB의 현재 소속 기업을 대조
    private Company requireCompany(LoginUser me) {
        if (me == null) {
            throw new ProofException(
                    ErrorCode.UNAUTHORIZED,
                    ErrorCode.UNAUTHORIZED.getMessage(),
                    List.of());
        }

        User user = userRepository.findById(me.userId())
                .orElseThrow(() -> new ProofException(
                        ErrorCode.UNAUTHORIZED,
                        ErrorCode.UNAUTHORIZED.getMessage(),
                        List.of()));

        Company company = user.getCompany();
        if (company == null || !me.isCompanyOf(company.getId())) {
            throw new ProofException(
                    ErrorCode.FORBIDDEN,
                    ErrorCode.FORBIDDEN.getMessage(),
                    List.of());
        }
        return company;
    }

    // 변경할 공고를 잠근 뒤 게시 기업과 담당자의 소속 기업이 같은지 확인
    private Posting requireOwnedPosting(LoginUser me, Long postingId) {
        Company company = requireCompany(me);

        Posting posting = postingRepository.findForUpdate(postingId)
                .orElseThrow(() -> new ProofException(
                        ErrorCode.NOT_FOUND,
                        ErrorCode.NOT_FOUND.getMessage(),
                        List.of()));

        Company owner = posting.getCompany();
        if (owner == null || !company.getId().equals(owner.getId())) {
            throw new ProofException(
                    ErrorCode.FORBIDDEN,
                    ErrorCode.FORBIDDEN.getMessage(),
                    List.of());
        }
        return posting;
    }

    // 자사 공고를 삭제하고 연결된 기록 때문에 삭제할 수 없으면 반환
    @Transactional
    public void delete(LoginUser me, Long postingId) {
        Posting posting = requireOwnedPosting(me, postingId);

        try {
            postingRepository.delete(posting);
            postingRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ProofException(
                    ErrorCode.CONFLICT,
                    "공고를 삭제할 수 없습니다.",
                    List.of());
        }
    }

    // 외부 공고 한 건의 판별 결과
    public enum CollectionResult {
       NEW,
       UPDATED,
       DUPLICATE
    }

    // 고용24 공고를 수집처와 외부 공고 ID로 조회해 신규·갱신·중복을 판별한다.
    @Transactional(readOnly = true)
        public CollectionResult classifyWork24Posting(WorkPostingData incoming) {
        if (incoming == null || !StringUtils.hasText(incoming.getExternalId())) {
                throw new ProofException(
                        ErrorCode.VALIDATION_FAILED,
                        ErrorCode.VALIDATION_FAILED.getMessage(),
                        List.of(new ApiResponse.FieldErrorDetail(
                                "externalId", "외부 공고 ID가 필요합니다.")));
        }

        return postingRepository
                .findByCollectSourceAndExternalId(
                        CollectSource.WORK24, incoming.getExternalId())
                .map(posting -> hasChanged(posting, incoming)
                        ? CollectionResult.UPDATED
                        : CollectionResult.DUPLICATE)
                .orElse(CollectionResult.NEW);
    }

    // DB에 저장된 공고와 이번에 수집한 공고의 필드를 비교한다.
    private boolean hasChanged(Posting posting, WorkPostingData incoming) {
    return !Objects.equals(posting.getOrgName(), incoming.getOrgName())
            || !Objects.equals(posting.getTitle(), incoming.getTitle())
            || !Objects.equals(posting.getJobCategory(), incoming.getJobCategory())
            || !Objects.equals(posting.getCareerLevel(), incoming.getCareerLevel())
            || !Objects.equals(posting.getEmploymentType(), incoming.getEmploymentType())
            || !Objects.equals(posting.getLocation(), incoming.getLocation())
            || !Objects.equals(posting.getKeywords(), incoming.getKeywords())
            || !Objects.equals(posting.getDescription(), incoming.getDescription())
            || !Objects.equals(posting.getCloseAt(), incoming.getCloseAt())
            || !Objects.equals(posting.getSourceUrl(), incoming.getSourceUrl());
    }
}
