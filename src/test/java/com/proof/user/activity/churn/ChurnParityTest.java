package com.proof.user.activity.churn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;
import com.proof.user.activity.churn.ChurnFeatures.DailyActivity;

/**
 * Spring 채점기 = python 채점기 확인
 * <p>고정 데이터(test/resources/churn): 공개 데이터 SNAP 회원 400명의 일별 활동 → python(personal/churn/score.py)이 낸
 * 특징 · 점수 · 위험 순위 · 이유. 같은 일별 활동을 Java로 계산해 모두 같은지 본다. 만드는 법: personal/churn/export_parity.py
 */
class ChurnParityTest {

	private static final long T = 20;

	private static List<String[]> csv(String name) throws IOException {
		try (InputStream in = ChurnParityTest.class.getResourceAsStream("/churn/" + name);
				BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			return r.lines().skip(1).map(l -> l.split(",", -1)).toList();
		}
	}

	@Test
	@DisplayName("같은 일별 활동이면 특징 6개 · 점수 · 위험 순위 · 이유가 python과 같다")
	void sameAsPython() throws IOException {
		ChurnModel model = ChurnModel.load(new ObjectMapper(), ChurnModel.DEFAULT_RESOURCE);
		List<DailyActivity> daily = new ArrayList<>();
		for (String[] c : csv("parity-daily.csv")) {
			daily.add(new DailyActivity(Long.parseLong(c[0]), Long.parseLong(c[1]), Integer.parseInt(c[2]),
					Integer.parseInt(c[3])));
		}
		Map<Long, ChurnModel.Result> got = model
				.score(ChurnFeatures.compute(daily, T, model.lookback(), model.horizon(), model.recencyCap()), 2)
				.stream().collect(Collectors.toMap(ChurnModel.Result::userId, Function.identity()));

		List<String[]> expected = csv("parity-expected.csv");
		assertThat(got).hasSize(expected.size()).hasSize(400);
		for (String[] e : expected) {
			ChurnModel.Result r = got.get(Long.parseLong(e[0]));
			assertThat(r).as("회원 %s", e[0]).isNotNull();
			for (int k = 0; k < ChurnFeatures.NAMES.size(); k++) {
				String name = ChurnFeatures.NAMES.get(k);
				assertThat(r.features().get(name)).as("회원 %s %s", e[0], name)
						.isCloseTo(Double.parseDouble(e[k + 1]), within(1e-9));
			}
			assertThat(r.score()).as("회원 %s 점수", e[0]).isCloseTo(Double.parseDouble(e[7]), within(1e-9));
			assertThat(r.riskRank()).as("회원 %s 순위", e[0]).isCloseTo(Double.parseDouble(e[8]), within(1e-9));
			List<String> reasons = e[9].isEmpty() ? List.of() : List.of(e[9].split("\\|"));
			assertThat(r.reasons()).as("회원 %s 이유", e[0]).isEqualTo(reasons);
		}
	}

	@Test
	@DisplayName("같은 값은 평균 순위 (pandas rank(pct=True)와 같음)")
	void pctRankTies() {
		assertThat(ChurnFeatures.pctRank(new double[] {3, 1, 3, 2}))
				.containsExactly(0.875, 0.25, 0.875, 0.5);
	}

	@Test
	@DisplayName("가장 긴 쉰 기간 — 14일 창의 앞 · 사이 · 뒤 빈 날 중 가장 긴 것")
	void maxGap() {
		// t=20, 창 = 6~19일. 활동 10 · 12일 → 앞 6~9(4일) · 사이 11(1일) · 뒤 13~19(7일)
		assertThat(ChurnFeatures.maxGap(new TreeSet<>(List.of(10L, 12L)), 20, 14)).isEqualTo(7);
		assertThat(ChurnFeatures.maxGap(new TreeSet<>(List.of(19L)), 20, 14)).isEqualTo(13);
	}
}
