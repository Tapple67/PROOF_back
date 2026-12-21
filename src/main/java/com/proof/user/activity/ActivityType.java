package com.proof.user.activity;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 회원 행동 종류 — 어떤 컨트롤러 메서드가 끝나면 어떤 행동으로 남길지 정한다.
 * <p>팀원 컨트롤러에 어노테이션을 붙이지 않으려고 "클래스#메서드" 이름으로 잡는다 (주소는 바뀔 수 있어서 쓰지 않음).
 * 메서드 이름이 바뀌면 기록이 빠지므로 ActivityTypeTest가 여기 적힌 메서드가 실제로 있는지 검사한다.
 */
public enum ActivityType {

	/** 접속 — 웹 · 앱이 켤 때 부르는 내 정보. 회원당 하루 1번만 남긴다 */
	VISIT("UserController#me"),
	/** 로그인 (일반 · 앱 소셜) */
	LOGIN("AuthController#login", "AuthController#socialAppToken"),
	/** 공고 목록 · 검색 */
	POSTING_SEARCH("PostingController#list"),
	/** 공고 상세 · 원문 */
	POSTING_VIEW("PostingController#detail", "PostingController#original"),
	/** 관심 공고 담기 */
	BOOKMARK_ADD("BookmarkController#save"),
	/** 관심 공고 빼기 */
	BOOKMARK_REMOVE("BookmarkController#remove"),
	/** 관심 공고 목록 */
	BOOKMARK_LIST("BookmarkController#list"),
	/** 자료 올리기 (PDF · GitHub · 새 버전) */
	DOCUMENT_UPLOAD("DocumentController#createPdf", "DocumentController#createGithub", "DocumentController#addPdfVersion"),
	/** 자료 목록 · 상세 · 원본 */
	DOCUMENT_VIEW("DocumentController#list", "DocumentController#detail", "DocumentController#original"),
	/** 자소서 첨삭 요청 */
	FEEDBACK_REQUEST("CoverLetterController#resumeFeedback"),
	/** 첨삭 · 본문 보기 */
	FEEDBACK_VIEW("CoverLetterController#savedFeedback", "CoverLetterController#resumeText"),
	/** 경험 공간에 자료 추가 */
	EXPERIENCE_ADD("ExperienceSpaceController#importDocument"),
	/** 경험 공간 보기 */
	EXPERIENCE_VIEW("ExperienceSpaceController#list"),
	/** 공고 비교 · 매칭 분석 */
	ANALYSIS_REQUEST("AnalysisController#compare", "AnalysisController#match"),
	/** 공고 추천 받기 */
	RECOMMENDATION("RecommendationController#recommend"),
	/** 지원하기 */
	APPLY("ApplicationController#submit"),
	/** 내 지원 목록 */
	APPLICATION_VIEW("ApplicationController#myList"),
	/** 챗봇 */
	CHAT("ChatController#chat");

	private final List<String> handlers;

	ActivityType(String... handlers) {
		this.handlers = List.of(handlers);
	}

	private static final Map<String, ActivityType> BY_HANDLER = Arrays.stream(values())
			.flatMap(type -> type.handlers.stream().map(handler -> Map.entry(handler, type)))
			.collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));

	/** "클래스#메서드"에 해당하는 행동 — 기록 대상이 아니면 비어 있음 */
	public static Optional<ActivityType> of(String handler) {
		return Optional.ofNullable(BY_HANDLER.get(handler));
	}

	/** 이 행동으로 잡는 "클래스#메서드" 목록 */
	public List<String> handlers() {
		return handlers;
	}

	/** 전체 "클래스#메서드" → 행동 표 (테스트용) */
	static Map<String, ActivityType> byHandler() {
		return BY_HANDLER;
	}
}
