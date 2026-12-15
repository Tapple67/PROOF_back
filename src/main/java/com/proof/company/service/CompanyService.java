package com.proof.company.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.proof.company.client.BusinessOcrClient;
import com.proof.company.client.NtsBusinessClient;
import com.proof.company.client.NtsResult;
import com.proof.company.dto.BusinessOcrResponse;
import com.proof.company.dto.BusinessVerifyRequest;
import com.proof.company.dto.BusinessVerifyResponse;
import com.proof.company.dto.CompanyRegisterRequest;
import com.proof.company.dto.CompanyRegisterResponse;
import com.proof.company.dto.CompanyResponse;
import com.proof.company.dto.CompanyReviewRequest;
import com.proof.company.dto.CompanyReviewResponse;
import com.proof.company.dto.RegCertFile;
import com.proof.company.entity.ApprovalStatus;
import com.proof.company.entity.Company;
import com.proof.company.repository.CompanyRepository;
import com.proof.global.common.ApiResponse;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.PageResponse;
import com.proof.global.common.ProofException;
import com.proof.global.common.SortValidator;
import com.proof.global.file.FileStorage;
import com.proof.user.entity.User;
import com.proof.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CompanyService {

	/** status 쿼리에서 '전체'를 뜻하는 값 */
	public static final String STATUS_ALL = "ALL";

	/** sort로 쓸 수 있는 필드 */
	private static final Set<String> SORTABLE = Set.of("createdAt", "id", "name", "approvalStatus", "reviewedAt");

	// 영문 · 숫자 · 특수문자를 각각 1개 이상, 8~64자 (AuthService와 같은 규칙 — 바꿀 때 둘 다 고친다)
	private static final Pattern PASSWORD_RULE =
			Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d)(?=.*[^A-Za-z\\d]).{8,64}$");

	/** 사업자등록증으로 받는 확장자 */
	private static final Set<String> REG_CERT_EXTENSIONS = Set.of("pdf", "jpg", "jpeg", "png");

	/** 사업자등록증을 저장할 하위 폴더 */
	private static final String REG_CERT_DIR = "companies";

	private final CompanyRepository companyRepository;
	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final FileStorage fileStorage;
	private final NtsBusinessClient ntsBusinessClient;
	private final BusinessOcrClient businessOcrClient;

	/**
	 * 기업 회원가입 — 회사와 담당자 계정(COMPANY · HR)을 함께 만든다.
	 * <p>국세청 진위확인: 일치하면 바로 승인(APPROVED), 불일치면 400, 국세청 장애면 승인 대기(PENDING).
	 * <p>검사를 모두 끝낸 뒤 파일을 저장하고, DB 저장이 실패하면 저장한 파일을 지운다.
	 */
	@Transactional
	public CompanyRegisterResponse register(CompanyRegisterRequest request) {
		// 1. 값 정리
		String email = request.email().trim().toLowerCase(Locale.ROOT);
		String name = request.name().trim();
		String companyName = request.companyName().trim();
		String industry = StringUtils.hasText(request.industry()) ? request.industry().trim() : null;

		// 2. 비밀번호 조합 규칙
		if (!PASSWORD_RULE.matcher(request.password()).matches()) {
			throw new ProofException(ErrorCode.INVALID_PASSWORD);
		}

		// 3. 파일 검사 (비었거나 PDF · JPG · PNG가 아니면 400)
		MultipartFile file = request.regCertFile();
		validateRegCertFile(file);

		// 4. 중복 검사
		if (userRepository.existsByEmail(email)) {
			throw new ProofException(ErrorCode.EMAIL_DUPLICATED);
		}
		if (companyRepository.existsByBusinessRegNo(request.businessRegNo())) {
			throw new ProofException(ErrorCode.BUSINESS_REG_NO_DUPLICATED);
		}

		// 5. 국세청 진위확인 — 화면에서 확인했어도 여기서 다시 한다 (화면을 거치지 않는 요청도 막기 위해)
		NtsResult ntsResult = ntsBusinessClient.validate(
				request.businessRegNo(), request.representativeName(), request.openDate());
		if (ntsResult == NtsResult.INVALID) {
			throw new ProofException(ErrorCode.BUSINESS_NOT_VERIFIED);
		}

		// 6. 비밀번호 해시
		String passwordHash = passwordEncoder.encode(request.password());

		// 7. 파일 저장 — 여기부터는 실패하면 되돌려야 한다
		String key = fileStorage.save(file, REG_CERT_DIR);

		// 8. DB 저장 — saveAndFlush로 바로 써서 UNIQUE 충돌이 이 try 안에서 나게 한다
		try {
			Company company = Company.createPending(companyName, request.businessRegNo(), industry, key);
			// 국세청 확인이 되면 바로 승인, 국세청 장애(UNAVAILABLE)면 승인 대기로 두고 관리자가 확인한다
			if (ntsResult == NtsResult.VALID) {
				company.approve();
			}
			companyRepository.saveAndFlush(company);
			User user = userRepository.saveAndFlush(
					User.createCompanyMember(email, passwordHash, name, company));

			// 9. 응답
			return CompanyRegisterResponse.from(user);
		} catch (DataIntegrityViolationException e) {
			// 4번 검사를 동시에 통과한 가입이 DB UNIQUE에 걸린 경우
			fileStorage.delete(key);
			throw new ProofException(ErrorCode.CONFLICT);
		} catch (RuntimeException e) {
			fileStorage.delete(key);
			throw e;
		}
	}

	/**
	 * 사업자등록증 읽기 (가입 화면에서 파일을 고르면) — 회사명 · 사업자번호 · 대표자명 · 개업일자를 채워 준다
	 * <p>파일은 저장하지 않는다. 가입할 때 같은 파일을 다시 받는다.
	 */
	public BusinessOcrResponse readRegCert(MultipartFile file) {
		validateRegCertFile(file);
		String ext = StringUtils.getFilenameExtension(file.getOriginalFilename()).toLowerCase(Locale.ROOT);
		try {
			return businessOcrClient.read(file.getBytes(), regCertMediaType(ext));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** 사업자 진위확인 (가입 화면의 "사업자 확인" 버튼) — DB는 보지 않고 국세청에만 물어본다 */
	public BusinessVerifyResponse verify(BusinessVerifyRequest request) {
		return new BusinessVerifyResponse(ntsBusinessClient.validate(
				request.businessRegNo(), request.representativeName(), request.openDate()));
	}

	/**
	 * 기업 승인·반려 (관리자) — 대기(PENDING) 중인 신청만 처리한다.
	 * <p>조회한 Company의 값만 바꾸면 트랜잭션이 끝날 때 변경 감지로 UPDATE된다 (save 불필요).
	 */
	@Transactional
	public CompanyReviewResponse review(Long companyId, CompanyReviewRequest request) {
		// 1. 요청 값 검사 — 바꿀 수 있는 상태는 APPROVED · REJECTED뿐, 반려면 사유 필수
		ApprovalStatus decision = request.approvalStatus();
		if (decision == ApprovalStatus.PENDING) {
			throw new ProofException(ErrorCode.VALIDATION_FAILED, ErrorCode.VALIDATION_FAILED.getMessage(),
					List.of(new ApiResponse.FieldErrorDetail("approvalStatus", "APPROVED / REJECTED 중 하나")));
		}
		if (decision == ApprovalStatus.REJECTED && !StringUtils.hasText(request.reviewNote())) {
			throw new ProofException(ErrorCode.REVIEW_NOTE_REQUIRED);
		}

		// 2. 회사 찾기 — 없으면 404
		Company company = companyRepository.findById(companyId)
				.orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

		// 3. 대기 중인 신청만 — 이미 처리됐으면 409
		if (company.getApprovalStatus() != ApprovalStatus.PENDING) {
			throw new ProofException(ErrorCode.ALREADY_REVIEWED);
		}

		// 4. 상태 바꾸기
		if (decision == ApprovalStatus.APPROVED) {
			company.approve();
		} else {
			company.reject(request.reviewNote().trim());
		}

		// 5. 응답
		return CompanyReviewResponse.from(company);
	}

	/**
	 * 사업자등록증 보기 (관리자) — 저장된 파일을 꺼내 돌려준다.
	 * <p>관리자 권한 검사는 보안 설정(/api/v1/admin/** → ADMIN)에서 한다.
	 */
	public RegCertFile getRegCert(Long companyId) {
		// 1. 회사 찾기 — 없으면 404
		Company company = companyRepository.findById(companyId)
				.orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

		// 2. 저장된 파일 찾기 — 키가 없거나 파일이 실제로 없으면 404 (더미 회사는 파일이 없다)
		String key = company.getRegCertFileKey();
		if (!StringUtils.hasText(key)) {
			throw new ProofException(ErrorCode.NOT_FOUND);
		}
		Resource resource = fileStorage.read(key);
		if (!resource.exists()) {
			throw new ProofException(ErrorCode.NOT_FOUND);
		}

		// 3. 확장자로 파일 종류 정하기 — 가입할 때 PDF · JPG · PNG만 받았다
		String ext = StringUtils.getFilenameExtension(key);
		ext = ext == null ? "" : ext.toLowerCase(Locale.ROOT);
		return new RegCertFile(resource, regCertMediaType(ext), "business_reg_cert_" + companyId + "." + ext);
	}

	/** 등록증 확장자 → 파일 종류 (가입할 때 PDF · JPG · PNG만 받는다) */
	private static MediaType regCertMediaType(String ext) {
		return switch (ext) {
			case "pdf" -> MediaType.APPLICATION_PDF;
			case "jpg", "jpeg" -> MediaType.IMAGE_JPEG;
			case "png" -> MediaType.IMAGE_PNG;
			default -> MediaType.APPLICATION_OCTET_STREAM;
		};
	}

	private static void validateRegCertFile(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new ProofException(ErrorCode.INVALID_FILE_TYPE);
		}
		String ext = StringUtils.getFilenameExtension(file.getOriginalFilename());
		if (ext == null || !REG_CERT_EXTENSIONS.contains(ext.toLowerCase(Locale.ROOT))) {
			throw new ProofException(ErrorCode.INVALID_FILE_TYPE);
		}
	}

	/**
	 * 기업 가입 신청 목록
	 *
	 * @param status  PENDING / APPROVED / REJECTED / ALL (null · 빈 값이면 PENDING)
	 * @param keyword 회사명 · 사업자등록번호 부분 검색 (null · 빈 값이면 조건 없음)
	 */
	public PageResponse<CompanyResponse> search(String status, String keyword, Pageable pageable) {
		SortValidator.requireSortable(pageable, SORTABLE);
		Page<Company> companies = companyRepository.search(parseStatus(status), normalize(keyword), pageable);

		// 기업별 첫 담당자를 IN 한 번으로 모은다 (N+1 방지)
		List<Long> ids = companies.getContent().stream().map(Company::getId).toList();
		Map<Long, User> applicants = ids.isEmpty() ? Map.of()
				: userRepository.findFirstMembersByCompanyIds(ids).stream()
						.collect(Collectors.toMap(u -> u.getCompany().getId(), Function.identity()));

		return PageResponse.from(companies.map(c -> CompanyResponse.of(c, applicants.get(c.getId()))));
	}

	private static ApprovalStatus parseStatus(String status) {
		if (!StringUtils.hasText(status)) {
			return ApprovalStatus.PENDING;
		}
		String s = status.trim().toUpperCase();
		if (STATUS_ALL.equals(s)) {
			return null;
		}
		try {
			return ApprovalStatus.valueOf(s);
		} catch (IllegalArgumentException e) {
			throw new ProofException(ErrorCode.VALIDATION_FAILED, ErrorCode.VALIDATION_FAILED.getMessage(),
					List.of(new ApiResponse.FieldErrorDetail("status", "PENDING / APPROVED / REJECTED / ALL 중 하나")));
		}
	}

	/** 부분 일치용 like 패턴 "%키워드%" (없으면 null — 조건 없음) */
	private static String normalize(String keyword) {
		return StringUtils.hasText(keyword) ? "%" + keyword.trim() + "%" : null;
	}
}
