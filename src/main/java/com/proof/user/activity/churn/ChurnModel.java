package com.proof.user.activity.churn;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.proof.user.activity.churn.ChurnFeatures.UserFeatures;

/**
 * 이탈 모델 — python에서 학습해 JSON으로 내보낸 로지스틱 회귀 (resources/churn/churn_model_v1.json).
 * <p>점수 = 1 / (1 + e^-z), z = 절편 + Σ 가중치 × (값 - 평균) / 표준편차.
 * 점수는 확률이 아니라 <b>순서</b>로만 쓴다 (다른 서비스 데이터로 학습했기 때문). 이유 = 점수를 올린(+) 특징 중 큰 순서.
 */
public class ChurnModel {

	public static final String DEFAULT_RESOURCE = "/churn/churn_model_v1.json";

	private final String version;
	private final int lookback;
	private final int horizon;
	private final int recencyCap;
	private final double intercept;
	private final List<Feature> features;

	record Feature(String name, String reason, double mean, double scale, double weight) {
	}

	/** 채점 결과 한 명 */
	public record Result(long userId, double score, double riskRank, List<String> reasons,
			Map<String, Double> features) {
	}

	ChurnModel(JsonNode spec) {
		this.version = "v" + spec.path("version").asInt();
		JsonNode problem = spec.path("problem");
		this.lookback = problem.path("lookback_days").asInt();
		this.horizon = problem.path("horizon_days").asInt();
		this.recencyCap = problem.path("recency_cap_days").asInt();
		this.intercept = spec.path("intercept").asDouble();
		List<Feature> list = new ArrayList<>();
		for (JsonNode f : spec.path("features")) {
			list.add(new Feature(f.path("name").asString(), f.path("reason").asString(),
					f.path("mean").asDouble(), f.path("scale").asDouble(), f.path("weight").asDouble()));
		}
		if (!list.stream().map(Feature::name).toList().equals(ChurnFeatures.NAMES)) {
			throw new IllegalStateException("모델 특징이 코드와 다릅니다: " + list);
		}
		this.features = List.copyOf(list);
	}

	public static ChurnModel load(ObjectMapper mapper, String resource) {
		try (InputStream in = ChurnModel.class.getResourceAsStream(resource)) {
			if (in == null) {
				throw new IllegalStateException("이탈 모델 파일이 없습니다: " + resource);
			}
			return new ChurnModel(mapper.readTree(in));
		} catch (IOException e) {
			throw new IllegalStateException("이탈 모델 파일을 읽지 못했습니다: " + resource, e);
		}
	}

	public String version() {
		return version;
	}

	public int lookback() {
		return lookback;
	}

	public int horizon() {
		return horizon;
	}

	public int recencyCap() {
		return recencyCap;
	}

	/** 대상 회원들을 채점 — 위험 순위는 이 목록 안에서 매긴다. 결과는 점수 높은 순 */
	public List<Result> score(List<UserFeatures> users, int topReasons) {
		int n = users.size();
		double[] scores = new double[n];
		List<List<String>> reasons = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			Map<String, Double> v = users.get(i).values();
			double z = intercept;
			List<double[]> contrib = new ArrayList<>(); // [기여도, 특징 번호]
			for (int k = 0; k < features.size(); k++) {
				Feature f = features.get(k);
				double c = f.weight() * (v.get(f.name()) - f.mean()) / f.scale();
				z += c;
				contrib.add(new double[] {c, k});
			}
			scores[i] = 1 / (1 + Math.exp(-z));
			reasons.add(contrib.stream()
					.filter(c -> c[0] > 0)
					.sorted(Comparator.comparingDouble((double[] c) -> c[0]).reversed())
					.limit(topReasons)
					.map(c -> features.get((int) c[1]).reason())
					.toList());
		}
		double[] ranks = ChurnFeatures.pctRank(scores);
		List<Result> out = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			out.add(new Result(users.get(i).userId(), scores[i], ranks[i], reasons.get(i), users.get(i).values()));
		}
		out.sort(Comparator.comparingDouble(Result::score).reversed().thenComparingLong(Result::userId));
		return out;
	}
}
