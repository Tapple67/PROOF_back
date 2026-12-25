package com.proof.user.activity.churn;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.proof.user.activity.churn.ChurnFeatures.UserFeatures;

/**
 * 이탈 모델 — python에서 학습한 LightGBM을 JSON으로 옮긴 것 (personal/churn/pipeline/core.py의 spec).
 * <p>나무마다 갈림길을 따라 내려가 도착한 잎의 값을 모두 더한 것이 z, 점수 = 1 / (1 + e^-z).
 * 점수는 확률이 아니라 <b>순서</b>로만 쓴다.
 * <p>이유 = 갈림길을 지날 때마다 값이 변한 만큼을 그 특징의 몫으로 모아, 점수를 올린(+) 특징 중 큰 순서.
 * 나무 모델은 "자주 왔는데도 위험"처럼 거꾸로 올리는 때도 있어, 값이 실제로 위험한 쪽일 때만 이유로 보여 준다.
 */
public class ChurnModel {

	/** DB에 쓰는 중인 모델이 없을 때 쓰는 첫 모델 */
	public static final String DEFAULT_RESOURCE = "/churn/churn_model_v2.json";

	private final String version;
	private final int lookback;
	private final int horizon;
	private final int recencyCap;
	private final int lifeDays;
	private final List<Feature> features;
	private final List<Tree> trees;

	/** sign: +1이면 클수록 위험, -1이면 작을수록 위험, 0이면 이유로 보여 주지 않음 · typical: 보통 회원의 값 */
	record Feature(String name, String reason, int sign, double typical) {
	}

	/** 칸 번호가 음수면 잎(-1 - 번호) */
	record Tree(int[] feature, double[] threshold, int[] left, int[] right, double[] value, double[] leaf) {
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
		this.lifeDays = problem.path("life_days").asInt();
		List<Feature> list = new ArrayList<>();
		for (JsonNode f : spec.path("features")) {
			list.add(new Feature(f.path("name").asString(), f.path("reason").asString(), f.path("sign").asInt(),
					f.path("typical").asDouble()));
		}
		if (!list.stream().map(Feature::name).toList().equals(ChurnFeatures.NAMES)) {
			throw new IllegalStateException("모델 특징이 코드와 다릅니다: " + list);
		}
		this.features = List.copyOf(list);
		List<Tree> all = new ArrayList<>();
		for (JsonNode t : spec.path("trees")) {
			all.add(check(new Tree(ints(t.path("f")), doubles(t.path("t")), ints(t.path("l")), ints(t.path("r")),
					doubles(t.path("v")), doubles(t.path("leaf")))));
		}
		if (all.isEmpty()) {
			throw new IllegalStateException("모델에 나무가 없습니다: " + version);
		}
		this.trees = List.copyOf(all);
	}

	/** 잘못된 모델이면 채점하다 멈추거나 끝없이 돌지 않게 읽을 때 막는다 (자식 칸은 언제나 부모보다 뒤에 있다) */
	private Tree check(Tree t) {
		int n = t.feature().length;
		boolean ok = t.threshold().length == n && t.left().length == n && t.right().length == n
				&& t.value().length == n && t.leaf().length == n + 1;
		for (int k = 0; ok && k < n; k++) {
			ok = t.feature()[k] >= 0 && t.feature()[k] < features.size();
			for (int next : new int[] {t.left()[k], t.right()[k]}) {
				ok = ok && (next < 0 ? -1 - next < t.leaf().length : next > k && next < n);
			}
		}
		if (!ok) {
			throw new IllegalStateException("모델의 나무 모양이 잘못됐습니다: " + version);
		}
		return t;
	}

	private static int[] ints(JsonNode a) {
		return IntStream.range(0, a.size()).map(i -> a.get(i).asInt()).toArray();
	}

	private static double[] doubles(JsonNode a) {
		return IntStream.range(0, a.size()).mapToDouble(i -> a.get(i).asDouble()).toArray();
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

	/** 채점에 필요한 로그 날 수 (가장 길게 보는 특징 기준) */
	public int lifeDays() {
		return lifeDays;
	}

	/** 대상 회원들을 채점 — 위험 순위는 이 목록 안에서 매긴다. 결과는 점수 높은 순 */
	public List<Result> score(List<UserFeatures> users, int topReasons) {
		int n = users.size();
		double[] scores = new double[n];
		List<List<String>> reasons = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			Map<String, Double> values = users.get(i).values();
			double[] x = features.stream().mapToDouble(f -> values.get(f.name())).toArray();
			double[] share = new double[x.length];
			double z = 0;
			for (Tree t : trees) {
				int k = t.feature().length == 0 ? -1 : 0;
				while (k >= 0) {
					int f = t.feature()[k];
					int next = x[f] <= t.threshold()[k] ? t.left()[k] : t.right()[k];
					share[f] += (next < 0 ? t.leaf()[-1 - next] : t.value()[next]) - t.value()[k];
					k = next;
				}
				z += t.leaf()[-1 - k];
			}
			scores[i] = 1 / (1 + Math.exp(-z));
			reasons.add(IntStream.range(0, x.length).boxed()
					.filter(f -> share[f] > 0 && features.get(f).sign() * (x[f] - features.get(f).typical()) > 0)
					.sorted(Comparator.comparingDouble((Integer f) -> share[f]).reversed())
					.limit(topReasons)
					.map(f -> features.get(f).reason())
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
