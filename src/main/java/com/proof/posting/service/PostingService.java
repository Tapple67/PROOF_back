package com.proof.posting.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import org.springframework.context.ApplicationEventPublisher;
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
import com.proof.posting.service.PostingAnalysisService.PostingPublished;
import com.proof.user.entity.User;
import com.proof.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PostingService {

    // PostgreSQL 스키마의 postings.current_version 기본값이다.
    private static final int INITIAL_POSTING_VERSION = 1;

    private final PostingRepository postingRepository;
    private final UserRepository userRepository;
    private final RequirementRepository requirementRepository;
    private final ApplicationEventPublisher events;

    // 기업의 공고 목록에 표시할 제목, 상태, 마감 일시를 반환한다.
    public record CompanyPostingSummary(
            Long id,
            String title,
            PostingStatus status,
            LocalDateTime closeAt) {
    }

    // 기업의 공고 상세에 수정 폼에서 사용하는 게시 상태를 함께 반환한다.
    public record CompanyPostingDetail(
            PostingDetailResponse posting,
            PostingStatus status) {
    }

    // 로그인 담당자의 소속 기업으로 공고를 임시저장하거나 바로 게시한다.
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

        Long postingId = postingRepository.insertManual(company, request);

        // 새 공고를 바로 게시하면 저장된 공고 ID와 최초 버전으로 분석 이벤트를 발행한다.
        if (status == PostingStatus.OPEN) {
            events.publishEvent(new PostingPublished(postingId, INITIAL_POSTING_VERSION));
        }

        return postingId;
    }

    // 개인 화면에 게시 중인 공고 목록을 반환한다.
    @Transactional(readOnly = true)
    public List<PostingDetailResponse> list() {
        return postingRepository.findAllByStatus(PostingStatus.OPEN)
                .stream()
                .map(PostingDetailResponse::from)
                .toList();
    }

    // 개인 화면에 게시 중인 공고의 본문과 현재 버전 요건을 반환한다.
    @Transactional(readOnly = true)
    public PostingDetailResponse detail(Long postingId) {
        Posting posting = postingRepository.findByIdAndStatus(postingId, PostingStatus.OPEN)
                .orElseThrow(() -> new ProofException(
                        ErrorCode.NOT_FOUND,
                        ErrorCode.NOT_FOUND.getMessage(),
                        List.of()));

        return toDetail(posting);
    }

    // 로그인한 담당자의 소속 기업에 속한 공고를 상태와 관계없이 조회한다.
    @Transactional(readOnly = true)
    public List<CompanyPostingSummary> listForCompany(LoginUser me) {
        Company company = requireCompany(me);
        return postingRepository.findAllByCompany_IdOrderByIdDesc(company.getId())
                .stream()
                .map(posting -> new CompanyPostingSummary(
                        posting.getId(),
                        posting.getTitle(),
                        posting.getStatus(),
                        posting.getCloseAt()))
                .toList();
    }

    // 기업 소유 공고의 상세를 조회하며 임시저장 공고도 포함한다.
    @Transactional(readOnly = true)
    public CompanyPostingDetail detailForCompany(LoginUser me, Long postingId) {
        Company company = requireCompany(me);
        Posting posting = postingRepository.findByIdAndCompany_Id(postingId, company.getId())
                .orElseThrow(() -> new ProofException(
                        ErrorCode.NOT_FOUND,
                        ErrorCode.NOT_FOUND.getMessage(),
                        List.of()));

        return new CompanyPostingDetail(toDetail(posting), posting.getStatus());
    }

    // 공고의 현재 버전에 속한 요건을 상세 응답에 담는다.
    private PostingDetailResponse toDetail(Posting posting) {
        List<RequirementResponse> requirements = requirementRepository
                .findAllByPosting_IdAndPostingVersion(
                        posting.getId(), posting.getCurrentVersion())
                .stream()
                .map(RequirementResponse::from)
                .toList();

        return PostingDetailResponse.from(posting, requirements);
    }

    // 자사 공고인지 확인한 뒤 공고 내용을 수정하거나 임시저장 공고를 게시한다.
    @Transactional
    public Long update(LoginUser me, Long postingId, PostingUpdateRequest request) {
        Posting posting = requireOwnedPosting(me, postingId);

        PostingStatus currentStatus = posting.getStatus();
        PostingStatus requestedStatus = request.getStatus();
        boolean firstPublish = currentStatus == PostingStatus.DRAFT
                && requestedStatus == PostingStatus.OPEN;

        if (requestedStatus != currentStatus && !firstPublish) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED,
                    ErrorCode.VALIDATION_FAILED.getMessage(),
                    List.of(new ApiResponse.FieldErrorDetail(
                            "status", "상태 변경은 임시 저장된 공고를 게시할 때만 가능합니다.")));
        }

        // Repository의 수정 SQL은 본문이 달라질 때만 공고 버전을 1 올린다.
        int updatedVersion = posting.getCurrentVersion();
        if (!Objects.equals(posting.getDescription(), request.getDescription())) {
            updatedVersion++;
        }

        postingRepository.updateOwnedPosting(
                posting.getId(),
                posting.getCompany().getId(),
                request,
                requestedStatus.name());

        // 임시저장 공고를 처음 게시하면 이번에 저장한 버전으로 분석을 요청한다.
        if (firstPublish) {
            events.publishEvent(new PostingPublished(postingId, updatedVersion));
        }

        return postingId;
    }

    // 로그인한 기업 담당자의 토큰 정보와 DB의 현재 소속 기업을 대조한다.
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

    // 변경할 공고를 잠근 뒤 로그인한 담당자의 소속 기업이 소유한 공고인지 확인한다.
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

    // 자사 공고를 삭제하고 연결된 데이터가 있으면 충돌 응답을 반환한다.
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

    // 외부 공고 한 건의 판별 결과다.
    public enum CollectionResult {
        NEW,
        UPDATED,
        DUPLICATE
    }

    // 고용24 공고를 수집처와 외부 공고 ID로 찾아 신규·갱신·중복을 판별한다.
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