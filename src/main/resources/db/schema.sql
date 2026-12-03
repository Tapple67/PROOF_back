-- =====================================================================
-- 프루프(Proof) DB 스키마 — ERD v8 (MySQL 8.0+ · InnoDB · utf8mb4)
-- tools/erd/make_ddl.py로 erd_data.py에서 생성. 직접 고치지 말고 스크립트를 고칠 것.
-- 테이블 18개 · 컬럼 158개
-- 코드값 컬럼은 VARCHAR + 서버(Enum) 검증. 임베딩은 벡터 DB (point id = chunks.id, experience_spaces.id)
-- =====================================================================

CREATE DATABASE IF NOT EXISTS proof DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE proof;

SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS push_tokens;
DROP TABLE IF EXISTS reports;
DROP TABLE IF EXISTS applications;
DROP TABLE IF EXISTS revision_suggestions;
DROP TABLE IF EXISTS cover_letter_answers;
DROP TABLE IF EXISTS evidences;
DROP TABLE IF EXISTS requirement_results;
DROP TABLE IF EXISTS analyses;
DROP TABLE IF EXISTS recommendations;
DROP TABLE IF EXISTS experience_spaces;
DROP TABLE IF EXISTS chunks;
DROP TABLE IF EXISTS document_versions;
DROP TABLE IF EXISTS documents;
DROP TABLE IF EXISTS bookmarks;
DROP TABLE IF EXISTS users;
DROP TABLE IF EXISTS requirements;
DROP TABLE IF EXISTS postings;
DROP TABLE IF EXISTS companies;
SET FOREIGN_KEY_CHECKS = 1;

-- 기업 (회원·권한)
CREATE TABLE companies (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '기업 ID',
  name VARCHAR(100) NOT NULL COMMENT '회사명',
  business_reg_no VARCHAR(20) NOT NULL COMMENT '사업자등록번호 (조회·확인)',
  industry VARCHAR(50) NULL COMMENT '업종',
  reg_cert_file_key VARCHAR(500) NOT NULL COMMENT '사업자등록증 파일 경로 (관리자 승인 심사)',
  approval_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '가입 승인 상태 → 코드값 APPROVAL_STATUS',
  review_note VARCHAR(500) NULL COMMENT '처리 메모 (반려 사유)',
  reviewed_at DATETIME(6) NULL COMMENT '승인·반려 일시',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '신청 일시',
  PRIMARY KEY (id),
  UNIQUE KEY uk_companies_business_reg_no (business_reg_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '기업 — 기업 가입 신청과 관리자 승인 (C01, A02)';

-- 공고 (공고)
CREATE TABLE postings (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '공고 ID',
  company_id BIGINT NULL COMMENT '플랫폼 가입 기업 (직접 등록한 채용 공고만. 수집 공고는 NULL)',
  org_name VARCHAR(100) NOT NULL COMMENT '표시용 기업·기관명 (수집 공고 포함)',
  collect_source VARCHAR(20) NOT NULL DEFAULT 'MANUAL' COMMENT '등록 경로 → 코드값 COLLECT_SOURCE (기업 직접 등록 / 고용24 수집 / 엑셀 일괄)',
  external_id VARCHAR(100) NULL COMMENT '수집 API 원본 공고 ID. UNIQUE(collect_source, external_id)',
  title VARCHAR(200) NOT NULL COMMENT '공고명',
  job_category VARCHAR(50) NULL COMMENT '직무 (예: 백엔드) — 공고 탐색 필터',
  career_level VARCHAR(20) NULL COMMENT '경력 (예: 신입)',
  employment_type VARCHAR(20) NULL COMMENT '고용 형태 (예: 정규직)',
  location VARCHAR(100) NULL COMMENT '근무지 (예: 서울 성수)',
  keywords VARCHAR(500) NULL COMMENT '핵심 기술 키워드 (예: Spring Boot, JPA, Docker)',
  description TEXT NOT NULL COMMENT '공고 본문 (요건 분석 대상)',
  original_file_key VARCHAR(500) NULL COMMENT '공고문 원본 파일 경로 (S3). 기업이 PDF로 올린 공고나 수집 공고의 첨부 파일 (원문 보기·요건 분해 입력)',
  source_url VARCHAR(500) NULL COMMENT '원문·공식 접수처 링크',
  close_at DATETIME(6) NULL COMMENT '마감 일시 (D-day, 마감 알림)',
  current_version INT NOT NULL DEFAULT 1 COMMENT '현재 공고 버전 (요건을 고치면 +1)',
  status VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT '게시 상태 → 코드값 POSTING_STATUS (임시 저장 / 게시 중 / 마감 / 비공개)',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '등록·수집 일시',
  embedding JSON NULL COMMENT '채용공고 본문 전체를 대표하는 임베딩 벡터',
  PRIMARY KEY (id),
  UNIQUE KEY uk_postings_collect_source_external_id (collect_source, external_id),
  KEY idx_postings_status_close_at (status, close_at),
  CONSTRAINT fk_postings_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '공고 — 채용 공고. 기업 직접 등록(C03) 또는 고용24 수집 (P09, P10)';

-- 공고 요건 (공고)
CREATE TABLE requirements (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '요건 ID',
  posting_id BIGINT NOT NULL COMMENT '소속 공고',
  posting_version INT NOT NULL COMMENT '공고 버전. 지원 당시 요건이 그대로 남도록 버전별로 행을 둠',
  kind VARCHAR(20) NOT NULL COMMENT '요건 종류 → 코드값 REQUIREMENT_KIND (필수 / 우대 / 담당 업무 / 인재상)',
  content TEXT NOT NULL COMMENT '요건 문장 (예: 운영 중 발생한 문제를 해결한 경험)',
  keyword VARCHAR(100) NULL COMMENT '정규화 키워드 (예: 테스트 코드) — 공통 보완 항목·레이더 차트',
  source_text TEXT NULL COMMENT '요건이 나온 공고 본문 문장 (P10 본문 강조)',
  PRIMARY KEY (id),
  KEY idx_requirements_posting_id_posting_version (posting_id, posting_version),
  CONSTRAINT fk_requirements_posting_id FOREIGN KEY (posting_id) REFERENCES postings (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '공고 요건 — 필수·우대·담당 업무·인재상. 공고 버전별로 고정 (C03, P10)';

-- 회원 (회원·권한)
CREATE TABLE users (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '회원 ID',
  email VARCHAR(255) NOT NULL COMMENT '로그인 이메일 (기업은 회사 이메일)',
  password_hash VARCHAR(255) NOT NULL COMMENT '비밀번호 해시(BCrypt)',
  name VARCHAR(50) NOT NULL COMMENT '이름',
  role VARCHAR(20) NOT NULL COMMENT '역할 → 코드값 USER_ROLE (개인 / 기업 / 관리자, JWT 권한)',
  company_id BIGINT NULL COMMENT '기업 담당자의 소속 기업',
  company_role VARCHAR(20) NULL COMMENT '기업 내 역할 → 코드값 COMPANY_ROLE (인사 담당 / 실무 담당자)',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '가입 일시',
  PRIMARY KEY (id),
  UNIQUE KEY uk_users_email (email),
  CONSTRAINT fk_users_company_id FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '회원 — 개인·기업 담당자·관리자 계정 (P01, C01)';

-- 관심 공고 (공고)
CREATE TABLE bookmarks (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '관심 공고 ID',
  user_id BIGINT NOT NULL COMMENT '회원. UNIQUE(user_id, posting_id)',
  posting_id BIGINT NOT NULL COMMENT '관심 공고',
  deadline_notified_at DATETIME(6) NULL COMMENT '[2차] 마감 D-3 푸시 보낸 시각 (중복 발송 방지)',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '저장 일시',
  PRIMARY KEY (id),
  UNIQUE KEY uk_bookmarks_user_id_posting_id (user_id, posting_id),
  CONSTRAINT fk_bookmarks_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_bookmarks_posting_id FOREIGN KEY (posting_id) REFERENCES postings (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '관심 공고 — 관심 공고 저장. 공통 보완 항목 집계(P02, P11)와 마감 D-3 알림(2차) 대상';

-- 내 자료 (문서)
CREATE TABLE documents (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '자료 ID',
  user_id BIGINT NOT NULL COMMENT '소유 회원',
  posting_id BIGINT NULL COMMENT '공고별 자기소개서일 때 대상 공고 (P11 ''모노랩스 신입 백엔드 개발자'')',
  title VARCHAR(200) NOT NULL COMMENT '자료 이름 (예: 김서윤_이력서, q-flow)',
  doc_type VARCHAR(30) NOT NULL COMMENT '자료 종류 → 코드값 DOC_TYPE',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '등록 일시',
  PRIMARY KEY (id),
  KEY idx_documents_user_id (user_id),
  CONSTRAINT fk_documents_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
  CONSTRAINT fk_documents_posting_id FOREIGN KEY (posting_id) REFERENCES postings (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '내 자료 — 이력서·자기소개서·포트폴리오·GitHub 저장소·증빙 (P03)';

-- 자료 버전 (문서)
CREATE TABLE document_versions (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '버전 ID',
  document_id BIGINT NOT NULL COMMENT '원본 자료',
  version_no INT NOT NULL COMMENT '버전 번호 (v2, v3). UNIQUE(document_id, version_no)',
  file_name VARCHAR(255) NULL COMMENT '업로드 파일명 (출처 ''파일명'')',
  s3_key VARCHAR(500) NULL COMMENT '파일 저장 경로',
  repo_url VARCHAR(500) NULL COMMENT 'GitHub 저장소 주소',
  commit_sha VARCHAR(40) NULL COMMENT 'GitHub 커밋 (P14 ''q-flow@a1b2c3d'')',
  page_count INT NULL COMMENT '페이지 수 (P03 ''2페이지'')',
  extract_method VARCHAR(20) NULL COMMENT '텍스트 추출 방식 → 코드값 EXTRACT_METHOD (텍스트 PDF / OCR / GitHub)',
  parse_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '추출 상태 → 코드값 PARSE_STATUS (P03 ''텍스트 추출 완료 / OCR 완료'')',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '업로드 일시',
  embedding JSON NULL COMMENT '해당 자료 버전 전체를 대표하는 임베딩 벡터',
  PRIMARY KEY (id),
  UNIQUE KEY uk_document_versions_document_id_version_no (document_id, version_no),
  CONSTRAINT fk_document_versions_document_id FOREIGN KEY (document_id) REFERENCES documents (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '자료 버전 — 자료의 불변 버전 (이력서 v2 → v3, GitHub 커밋). 분석·지원은 버전 단위 (P03, P13, P14)';

-- 문단 (문서)
CREATE TABLE chunks (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '문단 ID (벡터 DB point id와 같음)',
  version_id BIGINT NOT NULL COMMENT '소속 버전',
  chunk_index INT NOT NULL COMMENT '버전 안 순번',
  content TEXT NOT NULL COMMENT '문단 원문 (OCR 결과는 사용자가 고칠 수 있음, P03)',
  page_no INT NULL COMMENT 'PDF 페이지 (출처 ''p.4'')',
  source_path VARCHAR(500) NULL COMMENT 'GitHub 경로·PR (예: q-flow/README.md, PR #41) 또는 자소서 문항',
  PRIMARY KEY (id),
  KEY idx_chunks_version_id_chunk_index (version_id, chunk_index),
  FULLTEXT KEY ft_chunks_content (content) WITH PARSER ngram,
  CONSTRAINT fk_chunks_version_id FOREIGN KEY (version_id) REFERENCES document_versions (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '문단 — 버전을 나눈 검색 단위. 원문과 출처(페이지·GitHub 경로·자소서 문항) 보유 (P12)';

-- 경험 공간 (문서)
CREATE TABLE experience_spaces (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '노드 ID (벡터 DB point id와 같음)',
  user_id BIGINT NOT NULL COMMENT '소유 회원',
  parent_id BIGINT NULL COMMENT '상위 노드 (분류 노드는 NULL)',
  node_type VARCHAR(20) NOT NULL COMMENT '노드 단계 → 코드값 NODE_TYPE (분류 / 항목 / 세부 내용)',
  category VARCHAR(20) NOT NULL COMMENT '자료 분류 → 코드값 NODE_CATEGORY (이력서 / 포트폴리오 / GitHub)',
  field_type VARCHAR(30) NULL COMMENT '세부 내용 종류 → 코드값 NODE_FIELD (설명·사용 스킬·내 역할·문제 해결·성과 등)',
  title VARCHAR(200) NOT NULL COMMENT '노드 제목 (예: q-flow, 학력 · 자격증, 문제 해결 · PR #41)',
  content TEXT NULL COMMENT '노드 내용 (예: 수집 API 설계 · 구현 (3인 팀 중 백엔드))',
  version_id BIGINT NULL COMMENT '원본 자료 버전 (사용자가 직접 추가한 노드는 NULL)',
  source_location VARCHAR(200) NULL COMMENT '원본 위치 (예: README · PR #41, p.4~5)',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '같은 부모 안 표시 순서',
  is_edited BOOLEAN NOT NULL DEFAULT FALSE COMMENT '사용자가 고친 노드인지 (고친 내용은 다음 추천부터 반영)',
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '마지막 수정 일시',
  PRIMARY KEY (id),
  KEY idx_experience_spaces_user_id_parent_id_sort_order (user_id, parent_id, sort_order),
  CONSTRAINT fk_experience_spaces_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
  CONSTRAINT fk_experience_spaces_parent_id FOREIGN KEY (parent_id) REFERENCES experience_spaces (id) ON DELETE CASCADE,
  CONSTRAINT fk_experience_spaces_version_id FOREIGN KEY (version_id) REFERENCES document_versions (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '경험 공간 — 자료에서 옮겨 온 경험을 마인드맵 노드로 저장 (분류 → 항목 → 세부 내용). 사용자가 바로 고칠 수 있음 (P05, P06, M03)';

-- 공고 추천 (분석(RAG))
CREATE TABLE recommendations (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '추천 ID',
  user_id BIGINT NOT NULL COMMENT '요청 회원',
  status VARCHAR(20) NOT NULL DEFAULT 'SEARCHING' COMMENT '진행 상태 → 코드값 RECOMMEND_STATUS (공고 찾는 중 / 매칭률 계산 중 / 완료 / 실패)',
  candidate_count INT NULL COMMENT '찾은 후보 공고 수 (P09 ''추천 공고 · 5개'')',
  requested_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '요청 일시 (''다시 찾기''마다 새 행)',
  finished_at DATETIME(6) NULL COMMENT '완료 일시',
  PRIMARY KEY (id),
  KEY idx_recommendations_user_id_requested_at (user_id, requested_at),
  CONSTRAINT fk_recommendations_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '공고 추천 — 경험 공간 기준 공고 추천 1회. 후보 공고마다 분석을 만들어 매칭률 높은 순으로 보여줌 (P07~P09, M01)';

-- 분석 (분석(RAG))
CREATE TABLE analyses (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '분석 ID = 작업 번호 (#2341)',
  user_id BIGINT NOT NULL COMMENT '요청 회원',
  posting_id BIGINT NOT NULL COMMENT '대상 공고',
  posting_version INT NOT NULL COMMENT '분석에 쓴 공고 버전 (requirements.posting_version)',
  recommendation_id BIGINT NULL COMMENT '공고 추천에서 만들어진 분석이면 그 추천 (직접 요청한 분석은 NULL)',
  version_ids JSON NOT NULL COMMENT '이번 공고와 비교한 자료 버전 id 목록 (예: [12, 15, 21]). 분석 당시 버전을 고정 (P03 ''이번 공고와 비교할 자료'')',
  status VARCHAR(20) NOT NULL DEFAULT 'QUEUED' COMMENT '작업 상태 → 코드값 ANALYSIS_STATUS',
  current_step VARCHAR(20) NOT NULL DEFAULT 'QUEUE' COMMENT '진행 단계 → 코드값 ANALYSIS_STEP (A06 진행 상태)',
  attempt_count INT NOT NULL DEFAULT 0 COMMENT '시도 횟수 (최대 3번 재시도)',
  error_message VARCHAR(500) NULL COMMENT '실패 사유 (예: LLM 응답 시간 초과)',
  matched_count INT NULL COMMENT '충족 요건 수',
  evaluated_count INT NULL COMMENT '평가 대상 요건 수',
  match_rate DECIMAL(5,2) NULL COMMENT '매칭률(%) = 충족 ÷ 평가 대상 × 100. NULL = 산정 대기',
  requested_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '접수 일시 (대기 순서 기준)',
  finished_at DATETIME(6) NULL COMMENT '완료 일시 (처리 시간 측정)',
  PRIMARY KEY (id),
  KEY idx_analyses_status_requested_at (status, requested_at),
  KEY idx_analyses_user_id_posting_id (user_id, posting_id),
  KEY idx_analyses_recommendation_id (recommendation_id),
  CONSTRAINT fk_analyses_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
  CONSTRAINT fk_analyses_posting_id FOREIGN KEY (posting_id) REFERENCES postings (id) ON DELETE RESTRICT,
  CONSTRAINT fk_analyses_recommendation_id FOREIGN KEY (recommendation_id) REFERENCES recommendations (id) ON DELETE RESTRICT,
  CONSTRAINT chk_analyses_rate CHECK (match_rate IS NULL OR (match_rate >= 0 AND match_rate <= 100))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '분석 — 공고 1개 × 고른 자료 버전 분석 1회 (공고 추천이 만든 분석 포함). 작업 큐 상태·단계·재시도와 매칭률 저장 (P10, A06)';

-- 요건별 결과 (분석(RAG))
CREATE TABLE requirement_results (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '결과 ID',
  analysis_id BIGINT NOT NULL COMMENT '소속 분석',
  requirement_id BIGINT NOT NULL COMMENT '대상 요건. UNIQUE(analysis_id, requirement_id)',
  verdict VARCHAR(20) NOT NULL COMMENT '판정 → 코드값 VERDICT (충족 / 보완 필요 / 누락)',
  feedback TEXT NULL COMMENT '수정 방향 (예: 어떤 문제에서 본인이 어떤 조치를 했는지 추가)',
  feedback_example TEXT NULL COMMENT '수정 예시 문장 (P11 ''예: ...'')',
  interview_question VARCHAR(300) NULL COMMENT '근거가 부족한 요건의 면접 질문 (C05 ''면접 질문 준비'')',
  PRIMARY KEY (id),
  UNIQUE KEY uk_requirement_results_analysis_id_requirement_id (analysis_id, requirement_id),
  CONSTRAINT fk_requirement_results_analysis_id FOREIGN KEY (analysis_id) REFERENCES analyses (id) ON DELETE RESTRICT,
  CONSTRAINT fk_requirement_results_requirement_id FOREIGN KEY (requirement_id) REFERENCES requirements (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '요건별 결과 — 요건 하나의 판정(충족·보완 필요·누락)과 수정 방향 (P10, P12)';

-- 근거 (분석(RAG))
CREATE TABLE evidences (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '근거 ID',
  result_id BIGINT NOT NULL COMMENT '요건 결과',
  source_type VARCHAR(20) NOT NULL COMMENT '근거 출처 → 코드값 EVIDENCE_SOURCE (자료 문단 / 경험 공간)',
  chunk_id BIGINT NULL COMMENT '근거 문단 (source_type = CHUNK)',
  space_id BIGINT NULL COMMENT '근거 경험 공간 (source_type = SPACE, 예: GitHub › q-flow › 문제 해결)',
  evidence_role VARCHAR(20) NOT NULL DEFAULT 'SUPPORT' COMMENT '근거 역할 → 코드값 EVIDENCE_ROLE (근거 / 현재 문장)',
  quote TEXT NOT NULL COMMENT '화면에 보여줄 관련 문장',
  rank_no INT NOT NULL COMMENT '표시 순서',
  PRIMARY KEY (id),
  KEY idx_evidences_result_id_rank_no (result_id, rank_no),
  CONSTRAINT fk_evidences_result_id FOREIGN KEY (result_id) REFERENCES requirement_results (id) ON DELETE RESTRICT,
  CONSTRAINT fk_evidences_chunk_id FOREIGN KEY (chunk_id) REFERENCES chunks (id) ON DELETE RESTRICT,
  CONSTRAINT fk_evidences_space_id FOREIGN KEY (space_id) REFERENCES experience_spaces (id) ON DELETE RESTRICT,
  CONSTRAINT chk_evidences_source CHECK ((source_type = 'CHUNK' AND chunk_id IS NOT NULL AND space_id IS NULL) OR (source_type = 'SPACE' AND space_id IS NOT NULL AND chunk_id IS NULL))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '근거 — 요건 결과의 근거. 자료 문단 또는 경험 공간 노드를 가리킴 (P12, C05)';

-- 자소서 문항 (문서)
CREATE TABLE cover_letter_answers (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '문항 ID',
  version_id BIGINT NOT NULL COMMENT '자기소개서 버전 (첨삭을 반영하면 새 버전)',
  question_no INT NOT NULL COMMENT '문항 번호. UNIQUE(version_id, question_no)',
  question VARCHAR(300) NOT NULL COMMENT '문항 질문 (예: 지원 동기와 문제 해결 경험)',
  answer TEXT NOT NULL COMMENT '답변 내용',
  char_limit INT NULL COMMENT '글자 수 제한 (예: 1,000자)',
  PRIMARY KEY (id),
  UNIQUE KEY uk_cover_letter_answers_version_id_question_no (version_id, question_no),
  CONSTRAINT fk_cover_letter_answers_version_id FOREIGN KEY (version_id) REFERENCES document_versions (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '자소서 문항 — 자기소개서 버전의 문항별 질문과 답변·글자 수 제한 (P11)';

-- 첨삭 제안 (분석(RAG))
CREATE TABLE revision_suggestions (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '첨삭 제안 ID',
  answer_id BIGINT NOT NULL COMMENT '대상 문항',
  analysis_id BIGINT NOT NULL COMMENT '첨삭 기준이 된 분석 (공고 요건·근거)',
  change_type VARCHAR(20) NOT NULL COMMENT '변경 종류 → 코드값 CHANGE_TYPE (삭제 / 추가 / 바꾸기)',
  before_text TEXT NULL COMMENT '지울 원래 문장 (빨간 글자)',
  after_text TEXT NULL COMMENT '넣을 문장 (초록 글자)',
  reason_type VARCHAR(20) NOT NULL COMMENT '고친 이유 종류 → 코드값 REASON_TYPE (보완 / 인재상 / 누락)',
  reason VARCHAR(500) NOT NULL COMMENT '고친 이유 (예: 필수 요건 ''운영 중 문제 해결'' 설명이 부족했어요)',
  requirement_id BIGINT NULL COMMENT '관련 요건',
  space_id BIGINT NULL COMMENT '근거 경험 공간 (경험 공간에 있는 기록만 근거로 씀)',
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '반영 상태 → 코드값 SUGGESTION_STATUS (대기 / 반영 / 되돌림)',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '답변 안 표시 순서',
  PRIMARY KEY (id),
  KEY idx_revision_suggestions_answer_id_sort_order (answer_id, sort_order),
  CONSTRAINT fk_revision_suggestions_answer_id FOREIGN KEY (answer_id) REFERENCES cover_letter_answers (id) ON DELETE RESTRICT,
  CONSTRAINT fk_revision_suggestions_analysis_id FOREIGN KEY (analysis_id) REFERENCES analyses (id) ON DELETE RESTRICT,
  CONSTRAINT fk_revision_suggestions_requirement_id FOREIGN KEY (requirement_id) REFERENCES requirements (id) ON DELETE RESTRICT,
  CONSTRAINT fk_revision_suggestions_space_id FOREIGN KEY (space_id) REFERENCES experience_spaces (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '첨삭 제안 — 문항 답변의 삭제·추가 제안과 이유(보완·인재상·누락), 근거 경험 공간, 반영 여부 (P11)';

-- 지원 내역 (지원)
CREATE TABLE applications (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '지원 ID',
  posting_id BIGINT NOT NULL COMMENT '지원 공고. UNIQUE(posting_id, user_id)',
  user_id BIGINT NOT NULL COMMENT '지원자',
  analysis_id BIGINT NOT NULL COMMENT '제출한 분석 = 고정된 공고 버전·자료 버전·근거·매칭률',
  status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED' COMMENT '검토 상태 → 코드값 APPLICATION_STATUS (지원 완료 / 서류 검토 / 면접 제안)',
  submitted_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '제출 일시',
  PRIMARY KEY (id),
  UNIQUE KEY uk_applications_posting_id_user_id (posting_id, user_id),
  CONSTRAINT fk_applications_posting_id FOREIGN KEY (posting_id) REFERENCES postings (id) ON DELETE RESTRICT,
  CONSTRAINT fk_applications_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
  CONSTRAINT fk_applications_analysis_id FOREIGN KEY (analysis_id) REFERENCES analyses (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '지원 내역 — 지원 시 공고 버전·자료 버전·분석 결과를 고정한 제출본과 검토 상태 (P14, P15, C04, C05, A05)';

-- 신고 (운영)
CREATE TABLE reports (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '신고 ID',
  reporter_id BIGINT NOT NULL COMMENT '신고자',
  target_type VARCHAR(20) NOT NULL COMMENT '신고 대상 → 코드값 REPORT_TARGET (공고 / 분석 결과)',
  target_id BIGINT NOT NULL COMMENT '대상 ID (postings.id 또는 analyses.id)',
  reason VARCHAR(100) NOT NULL COMMENT '사유 (예: 허위 조건 의심, 근거 출처 오류, 마감일 오기재)',
  memo TEXT NULL COMMENT '신고자 메모',
  status VARCHAR(20) NOT NULL DEFAULT 'RECEIVED' COMMENT '처리 상태 → 코드값 REPORT_STATUS (접수 / 처리 중 / 처리 완료)',
  handle_note VARCHAR(500) NULL COMMENT '처리 내용 (예: 기업에 확인 요청 후 공고 비공개)',
  handled_at DATETIME(6) NULL COMMENT '처리 일시',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '접수 일시',
  PRIMARY KEY (id),
  KEY idx_reports_status_created_at (status, created_at),
  CONSTRAINT fk_reports_reporter_id FOREIGN KEY (reporter_id) REFERENCES users (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '신고 — 공고·분석 결과 신고와 관리자 처리 (A03)';

-- 푸시 토큰 (운영)
CREATE TABLE push_tokens (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '토큰 ID',
  user_id BIGINT NOT NULL COMMENT '회원',
  token VARCHAR(255) NOT NULL COMMENT 'FCM 기기 토큰',
  platform VARCHAR(20) NOT NULL COMMENT '기기 종류 → 코드값 PUSH_PLATFORM',
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '마지막 갱신 (만료 토큰 정리)',
  PRIMARY KEY (id),
  UNIQUE KEY uk_push_tokens_token (token),
  KEY idx_push_tokens_user_id (user_id),
  CONSTRAINT fk_push_tokens_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '푸시 토큰 — [2차] Flutter 앱 FCM 기기 토큰 — 관심 공고 마감 D-3 푸시';

