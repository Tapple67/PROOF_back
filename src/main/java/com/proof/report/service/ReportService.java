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

import com.proof.global.common.PageResponse;
import com.proof.global.common.SortValidator;
import com.proof.report.dto.ReportResponse;
import com.proof.report.entity.Report;
import com.proof.report.entity.ReportStatus;
import com.proof.report.entity.ReportTarget;
import com.proof.report.repository.ReportRepository;
import com.proof.report.repository.ReportRepository.TargetTitle;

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

	/**
	 * ADM-06 신고 목록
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
