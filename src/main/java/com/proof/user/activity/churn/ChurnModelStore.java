package com.proof.user.activity.churn;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.ObjectMapper;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.user.activity.churn.dto.ChurnModelItem;

import lombok.extern.slf4j.Slf4j;

/**
 * 이탈 모델 보관함 (churn_models) — 재학습 작업(python)이 모델을 넣고, 여기서 쓰는 중(ACTIVE)인 것을 읽는다.
 * <p>상태: PENDING 관리자 확인 대기 · ACTIVE 쓰는 중(하나뿐) · RETIRED 물러남 · REJECTED 거절 · SUPERSEDED 확인 전에 더 새 모델이 나옴
 */
@Slf4j
@Component
public class ChurnModelStore {

	private final JdbcTemplate jdbc;
	private final ObjectMapper mapper;
	private final ChurnModel fallback;
	private volatile ChurnModel cached;

	public ChurnModelStore(JdbcTemplate jdbc, ObjectMapper mapper,
			@Value("${churn.model-resource:" + ChurnModel.DEFAULT_RESOURCE + "}") String resource) {
		this.jdbc = jdbc;
		this.mapper = mapper;
		this.fallback = ChurnModel.load(mapper, resource);
	}

	/** 지금 쓰는 모델 — DB에 없거나 읽지 못하면 코드에 든 첫 모델 (채점이 멈추지 않게) */
	public ChurnModel current() {
		List<Integer> active = jdbc.queryForList("select version from churn_models where status = 'ACTIVE'", Integer.class);
		if (active.isEmpty()) {
			return fallback;
		}
		ChurnModel now = cached;
		if (now != null && now.version().equals("v" + active.get(0))) {
			return now;
		}
		try {
			now = read(active.get(0));
			cached = now;
			return now;
		} catch (RuntimeException e) {
			log.error("[이탈 모델] v{}을 읽지 못해 첫 모델로 채점합니다", active.get(0), e);
			return fallback;
		}
	}

	private ChurnModel read(int version) {
		return new ChurnModel(mapper.readTree(
				jdbc.queryForObject("select spec::text from churn_models where version = ?", String.class, version)));
	}

	/** 최근 모델 20개 (새것부터) */
	public List<ChurnModelItem> list() {
		return jdbc.query("select version, status, own_share, metrics::text as metrics,"
				+ " to_char(created_at, 'YYYY-MM-DD HH24:MI') as created_at,"
				+ " to_char(decided_at, 'YYYY-MM-DD HH24:MI') as decided_at"
				+ " from churn_models order by version desc limit 20",
				(rs, i) -> new ChurnModelItem(rs.getInt("version"), rs.getString("status"), rs.getDouble("own_share"),
						rs.getString("metrics") == null ? null : mapper.readTree(rs.getString("metrics")),
						rs.getString("created_at"), rs.getString("decided_at")));
	}

	/** 이 모델을 쓴다 — 확인 대기면 승인, 물러난 모델이면 되돌리기 */
	@Transactional
	public void activate(int version) {
		String status = lock(version);
		if (!List.of("PENDING", "RETIRED").contains(status)) {
			throw new ProofException(ErrorCode.CONFLICT);
		}
		read(version); // 읽을 수 없는 모델은 켜지 않는다
		jdbc.update("update churn_models set status = 'RETIRED' where status = 'ACTIVE'");
		jdbc.update("update churn_models set status = 'ACTIVE', decided_at = now() at time zone 'Asia/Seoul',"
				+ " approved = approved or status = 'PENDING' where version = ?", version);
	}

	/** 확인 대기 모델을 쓰지 않는다 */
	@Transactional
	public void reject(int version) {
		if (!"PENDING".equals(lock(version))) {
			throw new ProofException(ErrorCode.CONFLICT);
		}
		jdbc.update("update churn_models set status = 'REJECTED', decided_at = now() at time zone 'Asia/Seoul' where version = ?",
				version);
	}

	/** 재학습 작업과 동시에 바꾸지 않게 잠근다 (python도 같은 번호를 쓴다) */
	private String lock(int version) {
		jdbc.query("select pg_advisory_xact_lock(20261224)", rs -> null);
		List<String> status = jdbc.queryForList("select status from churn_models where version = ?", String.class, version);
		if (status.isEmpty()) {
			throw new ProofException(ErrorCode.NOT_FOUND);
		}
		return status.get(0);
	}
}
