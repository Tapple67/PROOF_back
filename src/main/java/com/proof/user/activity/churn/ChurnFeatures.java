package com.proof.user.activity.churn;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * 이탈 특징 8개 계산 — python 학습 코드(personal/churn/pipeline/core.py)와 같은 정의.
 * <p>날짜는 정수(LocalDate.toEpochDay)로 다룬다. 기준일 t 당일 활동은 쓰지 않는다 (t 전날까지).
 * <ul>
 * <li>대상: t 전 horizon(7)일 안에 한 번이라도 활동한 회원</li>
 * <li>recency: t - 마지막 활동일 (최대 28)</li>
 * <li>active_days: 최근 14일 중 활동한 날 수 / 14</li>
 * <li>trend: (최근 7일 행동 수 - 그 전 7일 행동 수) / (두 합 + 1)</li>
 * <li>max_gap: 최근 14일 안에서 연속으로 활동 안 한 가장 긴 날 수 / 14</li>
 * <li>volume_rank · variety_rank: 행동 수(log1p) · 하루 평균 행동 종류 수를 그날 대상 회원들 안에서 순위(0~1)로</li>
 * <li>active28: 최근 28일 중 활동한 날 비율</li>
 * <li>life_ratio: 최근 84일 안에서 처음 온 날부터 어제까지 중 활동한 날 비율</li>
 * </ul>
 */
public final class ChurnFeatures {

	public static final List<String> NAMES = List.of(
			"recency", "active_days", "trend", "max_gap", "volume_rank", "variety_rank",
			"active28", "life_ratio");

	private ChurnFeatures() {
	}

	/** 회원의 하루 활동 — day는 epochDay, n은 그날 행동 수, types는 그날 행동 종류 수 */
	public record DailyActivity(long userId, long day, int n, int types) {
	}

	/** 회원 한 명의 특징 (이름 → 값, NAMES 순서) */
	public record UserFeatures(long userId, Map<String, Double> values) {
	}

	public static List<UserFeatures> compute(Collection<DailyActivity> daily, long t,
			int lookback, int horizon, int recencyCap, int lifeDays) {
		// 회원별로 모으기 (t - lifeDays ~ t 전날)
		Map<Long, List<DailyActivity>> byUser = new LinkedHashMap<>();
		for (DailyActivity d : daily) {
			if (d.day() >= t - lifeDays && d.day() < t) {
				byUser.computeIfAbsent(d.userId(), k -> new ArrayList<>()).add(d);
			}
		}

		List<Long> users = new ArrayList<>();
		List<double[]> raw = new ArrayList<>(); // recency, active_days, trend, max_gap, volume, variety, active28, life_ratio
		for (Map.Entry<Long, List<DailyActivity>> e : byUser.entrySet()) {
			List<DailyActivity> rows = e.getValue();
			long last = rows.stream().mapToLong(DailyActivity::day).max().orElseThrow();
			if (last < t - horizon) {
				continue; // 최근 7일 안에 활동이 없으면 대상 아님 (이미 떠난 쪽)
			}
			TreeSet<Long> activeDays = new TreeSet<>();
			long late = 0;
			long early = 0;
			double typesSum = 0;
			int recentRows = 0;
			for (DailyActivity d : rows) {
				if (d.day() < t - lookback) {
					continue;
				}
				activeDays.add(d.day());
				if (d.day() >= t - horizon) {
					late += d.n();
				} else {
					early += d.n();
				}
				typesSum += d.types();
				recentRows++;
			}
			double recency = Math.min(t - last, recencyCap);
			double active = (double) activeDays.size() / lookback;
			double trend = (double) (late - early) / (late + early + 1);
			double maxGap = (double) maxGap(activeDays, t, lookback) / lookback;
			double volume = Math.log1p(late + early);
			double variety = recentRows == 0 ? 0 : typesSum / recentRows;
			users.add(e.getKey());
			raw.add(new double[] {recency, active, trend, maxGap, volume, variety,
					rows.stream().filter(d -> d.day() >= t - 28).map(DailyActivity::day).distinct().count() / 28.0,
					(double) rows.stream().map(DailyActivity::day).distinct().count()
							/ (t - rows.stream().mapToLong(DailyActivity::day).min().orElseThrow())});
		}

		double[] volumeRank = pctRank(raw.stream().mapToDouble(r -> r[4]).toArray());
		double[] varietyRank = pctRank(raw.stream().mapToDouble(r -> r[5]).toArray());
		List<UserFeatures> out = new ArrayList<>(users.size());
		for (int i = 0; i < users.size(); i++) {
			double[] r = raw.get(i);
			Map<String, Double> v = new LinkedHashMap<>();
			v.put("recency", r[0]);
			v.put("active_days", r[1]);
			v.put("trend", r[2]);
			v.put("max_gap", r[3]);
			v.put("volume_rank", volumeRank[i]);
			v.put("variety_rank", varietyRank[i]);
			v.put("active28", r[6]);
			v.put("life_ratio", r[7]);
			out.add(new UserFeatures(users.get(i), v));
		}
		return out;
	}

	/** 최근 lookback 일 안에서 연속으로 활동하지 않은 가장 긴 날 수 (활동한 날이 없으면 lookback) */
	static int maxGap(TreeSet<Long> days, long t, int lookback) {
		if (days.isEmpty()) {
			return lookback;
		}
		long prev = t - lookback - 1;
		long gap = 0;
		for (long d : days) {
			gap = Math.max(gap, d - prev - 1);
			prev = d;
		}
		return (int) Math.max(gap, t - prev - 1);
	}

	/** 백분위 순위 (같은 값은 평균 순위) / 개수 — pandas rank(pct=True)와 같음 */
	static double[] pctRank(double[] values) {
		int n = values.length;
		Integer[] idx = new Integer[n];
		for (int i = 0; i < n; i++) {
			idx[i] = i;
		}
		Arrays.sort(idx, Comparator.comparingDouble(i -> values[i]));
		double[] rank = new double[n];
		int i = 0;
		while (i < n) {
			int j = i;
			while (j + 1 < n && values[idx[j + 1]] == values[idx[i]]) {
				j++;
			}
			double avg = (i + j) / 2.0 + 1; // 1부터 세는 순위의 평균
			for (int k = i; k <= j; k++) {
				rank[idx[k]] = avg / n;
			}
			i = j + 1;
		}
		return rank;
	}
}
