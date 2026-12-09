package com.proof.report.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.proof.global.common.ApiResponse;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.PageResponse;
import com.proof.global.common.ProofException;
import com.proof.global.common.SortValidator;
import com.proof.report.dto.ReportCreateRequest;
import com.proof.report.dto.ReportCreateResponse;
import com.proof.report.dto.ReportHandleRequest;
import com.proof.report.dto.ReportHandleResponse;
import com.proof.report.dto.ReportResponse;
import com.proof.report.entity.Report;
import com.proof.report.entity.ReportStatus;
import com.proof.report.entity.ReportTarget;
import com.proof.report.repository.ReportRepository;
import com.proof.report.repository.ReportRepository.TargetTitle;
import com.proof.user.entity.User;
import com.proof.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportService {

	/** targetTitle 구분자 — "회사명 · 공고명" */
	static final String TITLE_SEPARATOR = " · ";

	/** sort로 쓸 수 있는 필드 */
	private static final Set<String> SORTABLE = Set.of("createdAt", "id", "status", "handledAt");

	private final ReportRepository reportRepository;
	private final UserRepository userRepository;

	/**
	 * 신고 접수 — 로그인한 사용자 누구나. 분석 결과는 본인 것만 신고할 수 있다.
	 */
	@Transactional
	public ReportCreateResponse create(Long reporterId, ReportCreateRequest request) {
		ReportTarget type = request.targetType();
		Long targetId = request.targetId();

		// 1. 대상 확인 — 없으면 404, 남의 분석 결과면 403
		if (type == ReportTarget.POSTING) {
			if (!reportRepository.existsPosting(targetId)) {
				throw new ProofException(ErrorCode.TARGET_NOT_FOUND);
			}
		} else {
			Long ownerId = reportRepository.findAnalysisOwnerId(targetId)
					.orElseThrow(() -> new ProofException(ErrorCode.TARGET_NOT_FOUND));
			if (!ownerId.equals(reporterId)) {
				throw new ProofException(ErrorCode.FORBIDDEN);
			}
		}

		// 2. 중복 신고 — 같은 대상에 처리 전(RECEIVED · IN_PROGRESS) 신고가 있으면 409
		if (reportRepository.existsByReporterIdAndTargetTypeAndTargetIdAndStatusNot(
				reporterId, type, targetId, ReportStatus.DONE)) {
			throw new ProofException(ErrorCode.DUPLICATE_REPORT);
		}

		// 3. 저장 — 신고자는 ID만 알면 되므로 SELECT 없이 참조만 만든다
		User reporter = userRepository.getReferenceById(reporterId);
		String memo = StringUtils.hasText(request.memo()) ? request.memo().trim() : null;
		Report report = reportRepository.save(
				Report.create(reporter, type, targetId, request.reason().trim(), memo));

		// 4. 응답
		return ReportCreateResponse.from(report);
	}

	/**
	 * 신고 처리 (관리자) — 처리 완료(DONE)된 신고는 다시 바꾸지 않는다.
	 * <p>공고 신고는 hideTarget으로 공고를 비공개(HIDDEN)로 돌릴 수 있다 (같은 트랜잭션).
	 */
	@Transactional
	public ReportHandleResponse handle(Long reportId, ReportHandleRequest request) {
		// 1. 요청 값 검사 — 바꿀 수 있는 상태는 IN_PROGRESS · DONE뿐, DONE이면 처리 내용 필수
		ReportStatus status = request.status();
		if (status == ReportStatus.RECEIVED) {
			throw new ProofException(ErrorCode.VALIDATION_FAILED, ErrorCode.VALIDATION_FAILED.getMessage(),
					List.of(new ApiResponse.FieldErrorDetail("status", "IN_PROGRESS / DONE 중 하나")));
		}
		String note = StringUtils.hasText(request.handleNote()) ? request.handleNote().trim() : null;
		if (status == ReportStatus.DONE && note == null) {
			throw new ProofException(ErrorCode.HANDLE_NOTE_REQUIRED);
		}

		// 2. 신고 찾기 — 없으면 404, 이미 처리 완료면 409
		Report report = reportRepository.findById(reportId)
				.orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));
		if (report.isDone()) {
			throw new ProofException(ErrorCode.ALREADY_HANDLED);
		}

		// 3. 공고 비공개는 공고 신고만
		if (request.hide() && report.getTargetType() != ReportTarget.POSTING) {
			throw new ProofException(ErrorCode.INVALID_HIDE_TARGET);
		}

		// 4. 상태 바꾸기 (변경 감지로 UPDATE)
		report.handle(status, note);

		// 5. 공고 비공개 — 공고가 이미 지워졌으면 바뀐 행이 0이라 targetHidden = false
		boolean hidden = request.hide() && reportRepository.hidePosting(report.getTargetId()) > 0;

		// 6. 응답
		return ReportHandleResponse.of(report, hidden);
	}

	/**
	 * 신고 목록
	 *
	 * @param status     null이면 전체 상태
	 * @param targetType null이면 공고 · 분석 결과 모두
	 */
	public PageResponse<ReportResponse> search(ReportStatus status, ReportTarget targetType, Pageable pageable) {
		SortValidator.requireSortable(pageable, SORTABLE);
		Page<Report> reports = reportRepository.search(status, targetType, pageable);

		// 대상 종류별로 ID를 모아 IN 한 번씩만 조회 (N+1 방지)
		Map<Long, String> postingTitles = titles(idsOf(reports.getContent(), ReportTarget.POSTING), true);
		Map<Long, String> analysisTitles = titles(idsOf(reports.getContent(), ReportTarget.ANALYSIS), false);

		return PageResponse.from(reports.map(r -> ReportResponse.of(r,
				(r.getTargetType() == ReportTarget.POSTING ? postingTitles : analysisTitles).get(r.getTargetId()))));
	}

	private static Set<Long> idsOf(List<Report> reports, ReportTarget type) {
		return reports.stream()
				.filter(r -> r.getTargetType() == type)
				.map(Report::getTargetId)
				.collect(Collectors.toSet());
	}

	private Map<Long, String> titles(Collection<Long> ids, boolean posting) {
		if (ids.isEmpty()) {
			return Map.of();
		}
		List<TargetTitle> rows = posting ? reportRepository.findPostingTitles(ids)
				: reportRepository.findAnalysisTitles(ids);
		return rows.stream().collect(Collectors.toMap(TargetTitle::getId, ReportService::format, (a, b) -> a));
	}

	private static String format(TargetTitle t) {
		return t.getOwnerName() == null ? t.getTitle() : t.getOwnerName() + TITLE_SEPARATOR + t.getTitle();
	}
}
