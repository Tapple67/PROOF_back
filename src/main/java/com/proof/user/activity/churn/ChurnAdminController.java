package com.proof.user.activity.churn;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.proof.global.common.ApiResponse;
import com.proof.user.activity.churn.dto.ChurnRiskResponse;
import com.proof.user.activity.churn.dto.ChurnRunResult;

import lombok.RequiredArgsConstructor;

/**
 * 이탈 위험 관리자 API — 관리자 권한 검사는 보안 설정(/api/v1/admin/** → ADMIN)에서 한다.
 */
@RestController
@RequiredArgsConstructor
public class ChurnAdminController {

	private final ChurnScoreJob job;
	private final ChurnScoreRepository repository;

	/** 이탈 채점 지금 한 번 실행 (시연 · 확인용) — 배치와 같은 일. 푸시는 같은 회원에게 7일에 한 번만 */
	@PostMapping("/api/v1/admin/churn/score")
	public ApiResponse<ChurnRunResult> score() {
		return ApiResponse.ok(job.runNow());
	}

	/** 위험 회원 목록 — date가 없으면 가장 최근 채점한 날 */
	@GetMapping("/api/v1/admin/churn/risks")
	public ApiResponse<ChurnRiskResponse> risks(
			@RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
			@RequestParam(name = "limit", defaultValue = "50") int limit) {
		LocalDate day = date != null ? date : repository.findLatestScoredOn();
		if (day == null) {
			return ApiResponse.ok(new ChurnRiskResponse(null, List.of()));
		}
		int size = Math.max(1, Math.min(limit, 500));
		List<ChurnRiskResponse.Item> items = repository.findRisks(day.toString(), size).stream()
				.map(r -> new ChurnRiskResponse.Item(r.getUserId(), r.getName(), r.getScore(), r.getRiskRank(),
						r.getReasons() == null ? List.of() : Arrays.asList(r.getReasons().split(", ")),
						r.getPushedAt()))
				.toList();
		return ApiResponse.ok(new ChurnRiskResponse(day, items));
	}
}
