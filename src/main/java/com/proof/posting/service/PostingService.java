package com.proof.posting.service;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.proof.company.entity.Company;
import com.proof.global.common.ApiResponse;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.file.FileStorage;
import com.proof.global.security.LoginUser;
import com.proof.posting.dto.PostingCreateRequest;
import com.proof.posting.dto.PostingDetailResponse;
import com.proof.posting.dto.PostingExtractResponse;
import com.proof.posting.dto.PostingUpdateRequest;
import com.proof.posting.dto.RequirementResponse;
import com.proof.posting.dto.WorkPostingData;
import com.proof.posting.entity.CollectSource;
import com.proof.posting.entity.Posting;
import com.proof.posting.entity.PostingAnalysisStatus;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.repository.PostingRepository;
import com.proof.posting.repository.PostingRepository.ApplicantTotal;
import com.proof.posting.repository.PostingRepository.PostingApplicantCount;
import com.proof.analysis.service.AnalysisCleanup;
import com.proof.posting.repository.RequirementRepository;
import com.proof.posting.service.PostingAnalysisService.PostingPublished;
import com.proof.user.entity.User;
import com.proof.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PostingService {

    private static final int INITIAL_POSTING_VERSION = 1;
    private static final long MAX_ATTACHMENT_SIZE = 10L * 1024 * 1024;
    private static final String ATTACHMENT_DIRECTORY = "postings";

    private final PostingRepository postingRepository;
    private final UserRepository userRepository;
    private final RequirementRepository requirementRepository;
    private final AnalysisCleanup analysisCleanup;
    private final ApplicationEventPublisher events;
    private final FileStorage storage;
    private final PostingExtractionService postingExtractionService;

    // 기업 채용 홈과 지원자 목록에서 사용하는 자사 공고 정보
    public record CompanyPostingSummary(
            Long id,
            String title,
            PostingStatus status,
            PostingAnalysisStatus analysisStatus,
            LocalDateTime closeAt,
            String jobCategory,
            String careerLevel,
            String employmentType,
            String location,
            Long applicantCount,
            Long newApplicantCount) {
    }

    // 기업 채용공고 목록에 표시할 정보
    public record CompanyPostingRow(
            Long id,
            String title,
            PostingStatus status,
            LocalDateTime closeAt,
            String jobCategory,
            String employmentType) {
    }

    public record CompanyPostingDetail(
            PostingDetailResponse posting,
            PostingStatus status) {
    }

    // 공고를 게시하려면 갖춰야 하는 제목과 본문 길이 (화면 Company.jsx와 같은 값)
    private static final int MIN_TITLE_LENGTH = 5;
    private static final int MIN_DESCRIPTION_LENGTH = 50;

    private record OriginalAttachment(
            String key,
            String name,
            String contentType) {
    }

    // 기존 JSON 등록 요청도 같은 등록 흐름으로 처리한다.
    @Transactional
    public Long create(LoginUser me, PostingCreateRequest request) {
        return create(me, request, null);
    }

    @Transactional
    public Long create(
            LoginUser me,
            PostingCreateRequest request,
            MultipartFile file) {

        Company company = requireCompany(me);

        PostingStatus status = request.getStatus();

        if (status != PostingStatus.DRAFT && status != PostingStatus.OPEN) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED,
                    ErrorCode.VALIDATION_FAILED.getMessage(),
                    List.of(new ApiResponse.FieldErrorDetail(
                            "status", "DRAFT 또는 OPEN을 입력해 주세요.")));
        }

        if (status == PostingStatus.OPEN) {
            requirePublishable(
                    request.getTitle(), request.getJobCategory(), request.getCareerLevel(),
                    request.getEmploymentType(), request.getLocation(), request.getDescription());
        }

        OriginalAttachment attachment = file == null ? null : saveOriginal(file);
        requirePostingContent(request.getDescription(), attachment != null);

        // 추출 미리보기에서 확인한 본문은 그대로 저장하고, 비어 있으면 게시 후 원본에서 추출한다.
        if (!StringUtils.hasText(request.getDescription())) {
            request.setDescription(null);
        }

        Long postingId = attachment == null
                ? postingRepository.insertManual(company, request)
                : postingRepository.insertManual(
                        company, request, attachment.key(),
                        attachment.name(), attachment.contentType());

        if (status == PostingStatus.OPEN) {
            postingRepository.updateAnalysisStatus(
                    postingId, PostingAnalysisStatus.PENDING);

            events.publishEvent(new PostingPublished(
                    postingId, INITIAL_POSTING_VERSION, attachment != null));
        }

        return postingId;
    }

    // 개인 화면에 게시 중이면서 마감되지 않은 공고를 검색·필터·정렬하여 페이지별로 반환한다.
    @Transactional(readOnly = true)
    public Page<PostingDetailResponse> list(
            int page,
            int size,
            String keyword,
            String jobCategory,
            String careerLevel,
            String employmentType,
            String sort) {

        requireValidPage(page, size);

        // 마감일이 없는 공고는 마감 임박순에서 맨 뒤에 나온다.
        Sort postingSort = switch (sort.strip().toUpperCase(Locale.ROOT)) {
            case "LATEST" -> Sort.by(Sort.Direction.DESC, "createdAt", "id");
            case "DEADLINE" -> Sort.by(Sort.Direction.ASC, "closeAt", "id");
            default -> throw new ProofException(
                    ErrorCode.VALIDATION_FAILED,
                    "올바른 정렬 기준을 입력해 주세요.");
        };

        Page<PostingDetailResponse> postings = postingRepository.findOpenPostings(
                        PostingStatus.OPEN,
                        LocalDateTime.now(),
                        keyword.strip(),
                        jobCategory.strip(),
                        careerLevel.strip(),
                        employmentType.strip(),
                        PageRequest.of(page, size, postingSort))
                .map(PostingDetailResponse::from);

        fillApplicantCounts(postings.getContent());
        return postings;
    }

    // 공고마다 따로 조회하지 않고 지원자 수를 한 번에 가져와 채운다.
    private void fillApplicantCounts(List<PostingDetailResponse> postings) {
        Map<Long, Long> counts = postingRepository
                .countApplicants(postings.stream().map(PostingDetailResponse::getId).toList())
                .stream()
                .collect(Collectors.toMap(
                        ApplicantTotal::getPostingId, ApplicantTotal::getApplicantCount));

        postings.forEach(posting ->
                posting.setApplicantCount(counts.getOrDefault(posting.getId(), 0L)));
    }

    // 페이지 번호와 조회 개수를 검증한다.
    private static void requireValidPage(int page, int size) {
        if (page < 0 || size < 1 || size > 100
                || (long) page * size > Integer.MAX_VALUE) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED,
                    "페이지 번호와 조회 개수(1~100)를 확인해 주세요.");
        }
    }

    // 게시 중인 공고의 본문과 현재 버전 요건을 반환한다.
    @Transactional(readOnly = true)
    public PostingDetailResponse detail(Long postingId) {
        Posting posting = postingRepository
                .findByIdAndStatus(postingId, PostingStatus.OPEN)
                .orElseThrow(() -> new ProofException(
                        ErrorCode.NOT_FOUND,
                        ErrorCode.NOT_FOUND.getMessage(),
                        List.of()));

        PostingDetailResponse response = toDetail(posting);
        fillApplicantCounts(List.of(response));
        return response;
    }

    // 자사 공고와 공고별 전체 지원자 수 및 신규 지원자 수를 조회한다.
    @Transactional(readOnly = true)
    public List<CompanyPostingSummary> listForCompany(LoginUser me) {
        Long companyId = requireCompany(me).getId();

        List<Posting> postings =
                postingRepository.findAllByCompany_IdOrderByIdDesc(companyId);

        // 공고마다 개별 조회하지 않고 지원자 수를 한 번에 가져온다.
        Map<Long, PostingApplicantCount> counts = postingRepository
                .findApplicantCountsByCompanyId(companyId)
                .stream()
                .collect(Collectors.toMap(
                        PostingApplicantCount::getPostingId,
                        count -> count));

        return postings.stream()
                .map(posting -> {
                    PostingApplicantCount count = counts.get(posting.getId());

                    return new CompanyPostingSummary(
                            posting.getId(),
                            posting.getTitle(),
                            posting.getStatus(),
                            posting.getAnalysisStatus(),
                            posting.getCloseAt(),
                            posting.getJobCategory(),
                            posting.getCareerLevel(),
                            posting.getEmploymentType(),
                            posting.getLocation(),
                            count == null ? 0L : count.getApplicantCount(),
                            count == null ? 0L : count.getNewApplicantCount());
                })
                .toList();
    }

    // 기업 회원의 자사 공고를 검색·필터·정렬하여 페이지별로 조회한다.
    @Transactional(readOnly = true)
    public Page<CompanyPostingRow> listForCompany(
            LoginUser me,
            int page,
            int size,
            String keyword,
            String status,
            String sort) {

        Long companyId = requireCompany(me).getId();

        requireValidPage(page, size);

        // 검색어의 앞뒤 공백을 제거하고 빈 검색어는 전체 조회로 처리한다.
        String searchKeyword = StringUtils.hasText(keyword)
                ? keyword.strip()
                : "";

        // 게시 상태 필터를 적용한다.
        PostingStatus postingStatus = switch (
                status.strip().toUpperCase(Locale.ROOT)) {
            case "ALL" -> null;
            case "OPEN" -> PostingStatus.OPEN;
            case "DRAFT" -> PostingStatus.DRAFT;
            case "CLOSED" -> PostingStatus.CLOSED;
            case "HIDDEN" -> PostingStatus.HIDDEN;
            default -> throw new ProofException(
                    ErrorCode.VALIDATION_FAILED,
                    "올바른 게시 상태를 입력해 주세요.");
        };

        // 등록일이나 마감일이 같으면 공고 ID로 순서를 결정한다.
        Sort postingSort = switch (
                sort.strip().toUpperCase(Locale.ROOT)) {
            case "LATEST" ->
                    Sort.by(Sort.Direction.DESC, "createdAt", "id");

            case "OLDEST" ->
                    Sort.by(Sort.Direction.ASC, "createdAt", "id");

            case "DEADLINE" ->
                    Sort.by(Sort.Direction.ASC, "closeAt", "id");

            default -> throw new ProofException(
                    ErrorCode.VALIDATION_FAILED,
                    "올바른 정렬 기준을 입력해 주세요.");
        };

        PageRequest pageable = PageRequest.of(page, size, postingSort);

        return postingRepository.findCompanyPostings(
                        companyId,
                        LocalDateTime.now(),
                        searchKeyword,
                        postingStatus,
                        pageable)
                .map(posting -> new CompanyPostingRow(
                        posting.getId(),
                        posting.getTitle(),
                        posting.getStatus(),
                        posting.getCloseAt(),
                        posting.getJobCategory(),
                        posting.getEmploymentType()));
    }

    // 자사 공고의 상세 정보와 게시 상태를 반환한다.
    @Transactional(readOnly = true)
    public CompanyPostingDetail detailForCompany(LoginUser me, Long postingId) {
        Company company = requireCompany(me);

        Posting posting = postingRepository.findByIdAndCompany_Id(
                        postingId, company.getId())
                .orElseThrow(() -> new ProofException(
                        ErrorCode.NOT_FOUND,
                        ErrorCode.NOT_FOUND.getMessage(),
                        List.of()));

        return new CompanyPostingDetail(toDetail(posting), posting.getStatus());
    }

    private PostingDetailResponse toDetail(Posting posting) {
        List<RequirementResponse> requirements = requirementRepository
                .findAllByPosting_IdAndPostingVersion(
                        posting.getId(), posting.getCurrentVersion())
                .stream()
                .map(RequirementResponse::from)
                .toList();

        return PostingDetailResponse.from(posting, requirements);
    }

    // 기존 JSON 수정 요청도 같은 수정 흐름으로 처리한다.
    @Transactional
    public Long update(
            LoginUser me,
            Long postingId,
            PostingUpdateRequest request) {
        return update(me, postingId, request, null);
    }

    @Transactional
    public Long update(
            LoginUser me,
            Long postingId,
            PostingUpdateRequest request,
            MultipartFile file) {

        Posting posting = requireOwnedPosting(me, postingId);

        PostingStatus currentStatus = posting.getStatus();
        PostingStatus requestedStatus = request.getStatus();

        if (currentStatus == PostingStatus.CLOSED) {
            throw new ProofException(
                    ErrorCode.CONFLICT,
                    "마감한 공고는 수정할 수 없어요.",
                    List.of());
        }

        boolean firstPublish = (currentStatus == PostingStatus.DRAFT)
                && (requestedStatus == PostingStatus.OPEN);

        if (requestedStatus == null
                || (requestedStatus != currentStatus && !firstPublish)) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED,
                    ErrorCode.VALIDATION_FAILED.getMessage(),
                    List.of(new ApiResponse.FieldErrorDetail(
                            "status",
                            "상태 변경은 임시 저장된 공고를 게시할 때만 가능합니다.")));
        }

        if (requestedStatus == PostingStatus.OPEN) {
            requirePublishable(
                    request.getTitle(), request.getJobCategory(), request.getCareerLevel(),
                    request.getEmploymentType(), request.getLocation(), request.getDescription());
        }

        OriginalAttachment attachment = file == null ? null : saveOriginal(file);

        boolean hasExistingAttachment =
                StringUtils.hasText(posting.getOriginalFileKey());

        if (!StringUtils.hasText(request.getDescription())) {
            // 새 원본에 본문을 보내지 않으면 게시 후 원본에서 다시 추출하고,
            // 제목이나 마감일만 바꿀 때는 기존 첨부에서 추출한 본문을 유지한다.
            request.setDescription(attachment == null && hasExistingAttachment ? posting.getDescription() : null);
        } else if (sameText(posting.getDescription(), request.getDescription())) {
            // 화면에서 앞뒤 공백만 제거된 본문은 바뀌지 않은 것으로 본다.
            request.setDescription(posting.getDescription());
        }

        requirePostingContent(
                request.getDescription(),
                (attachment != null) || hasExistingAttachment);

        boolean contentChanged = (attachment != null)
                || !Objects.equals(
                        posting.getDescription(), request.getDescription());

        int updatedVersion = posting.getCurrentVersion()
                + (contentChanged ? 1 : 0);

        Long companyId = posting.getCompany().getId();

        if (attachment == null) {
            postingRepository.updateOwnedPosting(
                    postingId, companyId, request, requestedStatus.name());
        } else {
            postingRepository.updateOwnedPostingWithOriginal(
                    postingId, companyId, request, requestedStatus.name(),
                    attachment.key(), attachment.name(), attachment.contentType());
        }

        // 최초 게시 또는 게시 중인 공고의 본문·원본이 바뀌면 분석을 요청한다.
        if (requestedStatus == PostingStatus.OPEN && (firstPublish || contentChanged)) {

            // 본문만 고친 경우에는 첨부 원본 대신 수정한 본문을 분석한다.
            boolean useOriginal = attachment != null
                    || (firstPublish && hasExistingAttachment);

            postingRepository.updateAnalysisStatus(
                    postingId, PostingAnalysisStatus.PENDING);

            events.publishEvent(
                    new PostingPublished(postingId, updatedVersion, useOriginal));
        }

        return postingId;
    }

    // 앞뒤 공백과 줄바꿈 형식을 빼고 본문이 같은지 비교한다.
    private static boolean sameText(String saved, String requested) {
        return saved != null && requested != null
                && saved.strip().replace("\r\n", "\n")
                        .equals(requested.strip().replace("\r\n", "\n"));
    }

    private void requirePostingContent(String description, boolean hasAttachment) {
        if (!StringUtils.hasText(description) && !hasAttachment) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED,
                    "공고 본문을 입력하거나 PDF·이미지를 첨부해 주세요.");
        }
    }

    // 게시하는 공고는 제목과 검색 조건을 모두 채우고, 본문을 직접 보낼 때는 너무 짧지 않아야 한다.
    private void requirePublishable(
            String title, String jobCategory, String careerLevel,
            String employmentType, String location, String description) {

        List<ApiResponse.FieldErrorDetail> details = new ArrayList<>();

        if (title == null || title.strip().length() < MIN_TITLE_LENGTH) {
            details.add(new ApiResponse.FieldErrorDetail(
                    "title", "제목을 " + MIN_TITLE_LENGTH + "자 이상 입력해 주세요."));
        }
        if (!StringUtils.hasText(jobCategory)) {
            details.add(new ApiResponse.FieldErrorDetail("jobCategory", "직무를 입력해 주세요."));
        }
        if (!StringUtils.hasText(careerLevel)) {
            details.add(new ApiResponse.FieldErrorDetail("careerLevel", "경력을 선택해 주세요."));
        }
        if (!StringUtils.hasText(employmentType)) {
            details.add(new ApiResponse.FieldErrorDetail("employmentType", "고용 형태를 선택해 주세요."));
        }
        if (!StringUtils.hasText(location)) {
            details.add(new ApiResponse.FieldErrorDetail("location", "근무지를 입력해 주세요."));
        }
        // 본문이 비어 있으면 첨부 원본에서 추출하므로 여기서는 길이만 본다.
        if (StringUtils.hasText(description)
                && description.replaceAll("\\s", "").length() < MIN_DESCRIPTION_LENGTH) {
            details.add(new ApiResponse.FieldErrorDetail(
                    "description", "본문을 공백 빼고 " + MIN_DESCRIPTION_LENGTH + "자 이상 입력해 주세요."));
        }

        if (!details.isEmpty()) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED, "게시하려면 표시된 칸을 채워 주세요.", details);
        }
    }

    // 공고 파일을 저장하지 않고 읽어 등록 화면의 칸별 값과 본문을 돌려준다.
    public PostingExtractResponse extract(LoginUser me, MultipartFile file) {
        requireCompany(me);
        String contentType = validateOriginal(file);

        try {
            return postingExtractionService.extract(file.getBytes(), contentType);
        } catch (IOException exception) {
            throw new ProofException(ErrorCode.VALIDATION_FAILED, "공고 파일을 읽을 수 없어요.");
        }
    }

    // 크기·파일명·확장자와 실제 파일의 시작 바이트를 검사하고 콘텐츠 타입을 돌려준다.
    private String validateOriginal(MultipartFile file) {
        if (file.getSize() > MAX_ATTACHMENT_SIZE) {
            throw new ProofException(ErrorCode.FILE_TOO_LARGE);
        }

        String name = file.getOriginalFilename();

        if (file.isEmpty() || !StringUtils.hasText(name) || name.length() > 255
                || name.contains("/") || name.contains("\\")
                || name.chars().anyMatch(Character::isISOControl)) {
            throw new ProofException(
                    ErrorCode.INVALID_FILE_TYPE,
                    "유효한 공고 파일을 선택해 주세요.");
        }

        String extension = StringUtils.getFilenameExtension(name);

        String contentType = switch (
                extension == null ? "" : extension.toLowerCase(Locale.ROOT)) {
            case "pdf" -> "application/pdf";
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            default -> throw new ProofException(
                    ErrorCode.INVALID_FILE_TYPE,
                    "PDF, PNG, JPG 파일만 첨부할 수 있어요.");
        };

        // 확장자와 실제 파일의 시작 바이트가 일치하는지 검사한다.
        byte[] signature = switch (contentType) {
            case "application/pdf" -> new byte[] {'%', 'P', 'D', 'F', '-'};
            case "image/png" -> new byte[] {
                    (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
            default -> new byte[] {
                    (byte) 0xff, (byte) 0xd8, (byte) 0xff};
        };

        try (InputStream input = file.getInputStream()) {
            if (!Arrays.equals(signature, input.readNBytes(signature.length))) {
                throw new ProofException(
                        ErrorCode.INVALID_FILE_TYPE,
                        "파일 내용과 확장자가 일치하지 않아요.");
            }
        } catch (IOException exception) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED,
                    "공고 파일을 읽을 수 없어요.");
        }
        return contentType;
    }

    private OriginalAttachment saveOriginal(MultipartFile file) {
        String contentType = validateOriginal(file);
        String key = storage.save(file, ATTACHMENT_DIRECTORY);

        // DB 저장이 롤백되면 이번 요청에서 저장한 파일을 정리한다.
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status == STATUS_ROLLED_BACK) {
                            storage.delete(key);
                        }
                    }
                });

        return new OriginalAttachment(key, file.getOriginalFilename(), contentType);
    }

    // 토큰의 기업 정보와 DB에 저장된 소속 기업을 대조한다.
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

    // 공고를 잠근 뒤 로그인한 기업이 해당 공고를 소유하는지 확인한다.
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

    // 기업이 직접 공고를 마감한다. 구직자 목록·추천·지원에서 바로 빠지고, 지원자 기록은 그대로 남는다.
    // 마감일이 없는 공고는 이 버튼으로 마감하기 전까지 계속 게시 중이다.
    @Transactional
    public void close(LoginUser me, Long postingId) {
        Posting posting = requireOwnedPosting(me, postingId);

        if (posting.getStatus() == PostingStatus.CLOSED) {
            return;
        }
        if (posting.getStatus() != PostingStatus.OPEN) {
            throw new ProofException(
                    ErrorCode.CONFLICT,
                    "게시 중인 공고만 마감할 수 있어요.",
                    List.of());
        }
        postingRepository.updateStatus(postingId, PostingStatus.CLOSED);
    }

    // 공고와 함께 요건, 이 공고로 만든 매칭 결과를 지운다. 관심 공고와 첨삭 결과는 DB가 함께 지운다.
    // 지원자가 있는 공고는 지원 기록을 남겨야 하므로 지우지 않는다. 공고 행을 잠가 지원과 겹치지 않게 한다.
    @Transactional
    public void delete(LoginUser me, Long postingId) {
        Posting posting = requireOwnedPosting(me, postingId);
        String fileKey = posting.getOriginalFileKey();

        List<Long> analysisIds = analysisCleanup.findIdsByPostingId(postingId);
        if (analysisCleanup.hasApplicants(postingId) || analysisCleanup.usedByApplication(analysisIds)) {
            throw new ProofException(
                    ErrorCode.CONFLICT,
                    "지원자가 있는 공고는 삭제할 수 없어요. 마감해 주세요.",
                    List.of());
        }

        try {
            analysisCleanup.deleteAll(analysisIds);
            requirementRepository.deleteAllByPostingId(postingId);
            postingRepository.delete(posting);
            postingRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new ProofException(
                    ErrorCode.CONFLICT,
                    "다른 데이터에서 참조 중인 공고는 삭제할 수 없어요.",
                    List.of());
        }

        // DB 삭제가 확정된 뒤 원본 파일을 지운다.
        if (StringUtils.hasText(fileKey)) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            storage.delete(fileKey);
                        }
                    });
        }
    }

    public enum CollectionResult {
        NEW,
        UPDATED,
        DUPLICATE
    }

    // 고용24 공고를 신규·갱신·중복으로 판별한다.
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