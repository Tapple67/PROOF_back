package com.proof.user.activity.churn;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.proof.notification.push.FcmSender;
import com.proof.notification.repository.DeadlineNotifyRepository;
import com.proof.notification.repository.DeadlineNotifyRepository.UserToken;
import com.proof.user.activity.churn.ChurnFeatures.DailyActivity;
import com.proof.user.activity.churn.ChurnFeatures.UserFeatures;
import com.proof.user.activity.churn.dto.ChurnRunResult;

import lombok.extern.slf4j.Slf4j;

/**
 * 이탈 위험 채점 — 행동 로그 모으기 → 특징 → 채점 → churn_scores 저장 → 위험 상위 회원에게 푸시.
 * <ol>
 * <li>기준일(오늘, 한국 날짜) 전 84일 로그를 회원 × 날짜로 모은다 (오늘 활동은 빼고)</li>
 * <li>최근 7일 안에 활동한 회원만 채점 — 로그는 개인 회원만 남으므로 개인 회원만 대상</li>
 * <li>같은 날 다시 돌리면 점수를 덮어쓰고, 보낸 푸시 기록은 그대로 둔다</li>
 * <li>위험 순위 상위(기본 10%) 중 최근 5일 안에 이 푸시를 받지 않은 회원에게 보낸다</li>
 * <li>단, 그중 5명에 1명은 일부러 보내지 않는다 — 푸시 때문에 돌아온 회원을 보고 모델이 거꾸로 배우지 않게, 그리고 푸시 효과를 재려고</li>
 * </ol>
 * 90일 지난 점수는 실행할 때 같이 지운다 (실서버가 새벽에 꺼져 있어 따로 정리 작업을 두지 않음).
 * <p>FCM 전송은 DB 트랜잭션 밖에서 한다 (마감 알림과 같은 방식: 저장 → 전송 → 보낸 시각 기록).
 */
@Slf4j
@Service
public class ChurnScoringService {

	/** 알림 data.type — 앱은 구분용으로만 쓴다 */
	public static final String TYPE = "CHURN_RISK";
	public static final String TITLE = "요즘 프루프에 뜸하셨네요";
	public static final String BODY = "새로 올라온 공고와 내 자료에 맞는 추천을 확인해 보세요";
	/** 같은 회원에게 이 푸시를 다시 보내기까지 쉬는 날 */
	public static final int PUSH_COOLDOWN_DAYS = 5;
	/** 일부러 안 보내는 회원을 다시 고르는 간격 (12주) — 한 회원이 계속 못 받지 않게 */
	public static final int HOLD_BLOCK_DAYS = 84;
	/** 점수 보관 날 수 (행동 로그와 같음) */
	public static final int RETENTION_DAYS = 90;

	private final ChurnScoreRepository repository;
	private final DeadlineNotifyRepository tokenRepository;
	private final FcmSender fcmSender;
	private final TransactionTemplate tx;
	private final Supplier<ChurnModel> models;
	private final double pushTopRatio;
	private final double holdRatio;
	private final boolean pushEnabled;

	@Autowired
	public ChurnScoringService(ChurnScoreRepository repository, DeadlineNotifyRepository tokenRepository,
			FcmSender fcmSender, TransactionTemplate tx, ChurnModelStore models,
			@Value("${churn.push.top-ratio:0.1}") double pushTopRatio,
			@Value("${churn.push.hold-ratio:0.2}") double holdRatio,
			@Value("${churn.push.enabled:true}") boolean pushEnabled) {
		this(repository, tokenRepository, fcmSender, tx, models::current, pushTopRatio, holdRatio, pushEnabled);
	}

	ChurnScoringService(ChurnScoreRepository repository, DeadlineNotifyRepository tokenRepository,
			FcmSender fcmSender, TransactionTemplate tx, Supplier<ChurnModel> models, double pushTopRatio,
			double holdRatio, boolean pushEnabled) {
		this.repository = repository;
		this.tokenRepository = tokenRepository;
		this.fcmSender = fcmSender;
		this.tx = tx;
		this.models = models;
		this.pushTopRatio = pushTopRatio;
		this.holdRatio = holdRatio;
		this.pushEnabled = pushEnabled;
	}

	/**
	 * 이번 12주 동안 푸시를 보내지 않을 회원인가 — 회원 번호와 기간만으로 정해져 언제 물어도 답이 같다.
	 * 날마다 새로 뽑으면 어제 안 보낸 회원에게 오늘 보내게 되어 비교가 안 된다.
	 */
	static boolean isHeld(long userId, LocalDate day, double ratio) {
		long block = Math.floorDiv(day.toEpochDay(), HOLD_BLOCK_DAYS);
		return new SplittableRandom(userId * 1_000_003L + block).nextDouble() < ratio;
	}

	/** today(한국 날짜) 기준으로 채점 · 저장 · 푸시 */
	public ChurnRunResult run(LocalDate today, LocalDateTime now) {
		ChurnModel model = models.get();
		String from = today.minusDays(model.lifeDays()).toString();
		List<DailyActivity> daily = repository
				.findDaily(from.toString(), today.toString()).stream()
				.map(r -> new DailyActivity(r.getUserId(), LocalDate.parse(r.getDay()).toEpochDay(),
						r.getN().intValue(), r.getTypes().intValue()))
				.toList();
		List<UserFeatures> features = ChurnFeatures.compute(daily, today.toEpochDay(), model.lookback(),
				model.horizon(), model.recencyCap(), model.lifeDays());
		Map<Long, Map<String, Double>> extra = new HashMap<>();
		repository.findActionCounts(from, today.toString()).forEach(r -> extra
				.computeIfAbsent(r.getUserId(), k -> new HashMap<>()).put(r.getAction(), r.getN().doubleValue()));
		List<ChurnModel.Result> results = model.score(features, 2);

		// 저장 (같은 날이면 덮어쓰기)
		List<ChurnScore> saved = tx.execute(status -> {
			Map<Long, ChurnScore> existing = repository.findByScoredOn(today).stream()
					.collect(Collectors.toMap(ChurnScore::getUserId, Function.identity()));
			List<ChurnScore> rows = new ArrayList<>(results.size());
			for (ChurnModel.Result r : results) {
				ChurnScore row = existing.getOrDefault(r.userId(), ChurnScore.of(r.userId(), today));
				row.update(r, extra.getOrDefault(r.userId(), Map.of()), model.version());
				rows.add(row);
			}
			return repository.saveAll(rows);
		});

		// 위험 상위 → 최근에 받은 회원 빼기 → 보내기
		List<ChurnScore> risky = saved.stream().filter(s -> s.getRiskRank() > 1 - pushTopRatio).toList();
		int alreadyPushed = 0;
		int noToken = 0;
		int sent = 0;
		List<Long> pushedIds = new ArrayList<>();
		List<Long> heldIds = new ArrayList<>();
		if (pushEnabled && !risky.isEmpty()) {
			Set<Long> riskyIds = risky.stream().map(ChurnScore::getUserId).collect(Collectors.toSet());
			Set<Long> recent = new HashSet<>(repository
					.findPushedSince(today.minusDays(PUSH_COOLDOWN_DAYS - 1L), riskyIds));
			Map<Long, List<String>> tokens = tokenRepository.findTokens(riskyIds).stream()
					.collect(Collectors.groupingBy(UserToken::getUserId, LinkedHashMap::new,
							Collectors.mapping(UserToken::getToken, Collectors.toList())));
			Set<String> invalid = new HashSet<>();
			for (ChurnScore s : risky) {
				if (recent.contains(s.getUserId())) {
					alreadyPushed++;
					continue;
				}
				List<String> userTokens = tokens.getOrDefault(s.getUserId(), List.of()).stream()
						.filter(t -> !invalid.contains(t)).toList();
				if (userTokens.isEmpty()) {
					noToken++;
					continue;
				}
				if (isHeld(s.getUserId(), today, holdRatio)) {
					heldIds.add(s.getId());
					continue;
				}
				FcmSender.SendResult result = fcmSender.send(userTokens, TITLE, BODY, Map.of("type", TYPE));
				invalid.addAll(result.invalidTokens());
				sent += result.successCount();
				if (result.successCount() > 0) {
					pushedIds.add(s.getId());
				}
			}
			if (!heldIds.isEmpty()) {
				tx.executeWithoutResult(status -> repository.findAllById(heldIds)
						.forEach(row -> row.markHeld(now)));
			}
			if (!pushedIds.isEmpty()) {
				tx.executeWithoutResult(status -> repository.findAllById(pushedIds)
						.forEach(row -> row.markPushed(now)));
			}
			if (!invalid.isEmpty()) {
				tokenRepository.deleteTokens(invalid);
			}
		}

		// 보관 기간(90일)이 지난 점수 지우기
		repository.deleteOlderThan(today.minusDays(RETENTION_DAYS));

		ChurnRunResult result = new ChurnRunResult(today, model.version(), saved.size(), risky.size(),
				pushedIds.size(), alreadyPushed, heldIds.size(), noToken, sent);
		log.info("[이탈 채점] {}", result);
		return result;
	}

}
