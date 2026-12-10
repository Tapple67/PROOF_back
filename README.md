# 프루프(Proof) 백엔드

> 지원서를 내기 전에, 내 설명을 뒷받침하는 근거가 어디 있는지 확인하는 서비스

신입 개발자가 등록한 이력서·포트폴리오 PDF·GitHub 자료를 채용공고의 요건과 하나씩 대조해서
**요건별 근거와 보완점**을 보여 주고, 그 결과를 **공고별 매칭률(%)** 로 요약합니다.
이 저장소는 서비스·권한·데이터 처리를 맡는 **Spring Boot 서버**입니다. RAG·벡터 검색은 Python(FastAPI) 서버가 맡습니다.

<br>

## 개발 기간

### 2026.11.24~2026.12.28


## 팀원 및 역할

| 팀원 | 담당 | 주요 역할 |
| --- | --- | --- |
| 김승연 (팀장) | 개인 자료·경험 관리 | 이력서·포트폴리오 PDF와 GitHub README 등록, 문서 버전 관리, 경험 공간 API 및 분석·첨삭 결과 연동 |
| 최윤성 | 회원·기업·운영 관리 | 회원가입·로그인, JWT 인증과 역할별 권한 관리, 기업 승인·반려, 신고 및 알림 토큰 관리 |
| 남서은 | 채용공고·지원 관리 | 공고 등록·수집, 관심 공고 관리, 지원 제출본 보존 및 기업 검토 기능 |
| 안현준 | 공고 분석·매칭·추천 | 공고 요건 추출, 요건별 근거 판정과 매칭률 산정, React·Spring 코드 취합 |
| 권유린 | 문서 처리·자기소개서 첨삭 | PDF·README 텍스트 처리, 문단 분할과 임베딩, 근거 문단 검색 및 자기소개서 첨삭 |


## 핵심 흐름 (1차)

```
내 자료 등록 → 공고 요건 분석 → 근거 매칭·피드백 → 매칭률 확인 → 제출본 검토
```

| 단계 | 내용 |
|---|---|
| 내 자료 등록 | 이력서·포트폴리오 PDF·GitHub 자료를 등록하고, 이번 공고와 비교할 자료(버전)를 고른다 |
| 공고 요건 분석 | 공고 본문을 필수·우대 요건과 담당 업무로 나누고 근거 문구와 함께 저장한다 |
| 근거 매칭·피드백 | 요건마다 관련 문단과 출처(파일명·페이지 또는 GitHub 경로)를 연결하고, 설명이 부족하면 수정 방향을 제안한다 |
| 매칭률 확인 | 요건별 판정을 한 개의 백분율로 요약해 공고 상세에서 보여 준다 |
| 제출본 검토 | 지원할 때 공고·문서 버전·분석 결과를 고정한다. 자료를 고쳐 재분석해도 제출한 점수는 그대로다 |

### 매칭률 산식

```
매칭률 = 근거가 확인된 요건 수 ÷ 평가 대상 요건 수 × 100
```

- 요건 5개 중 3개에서 근거가 확인되면 **60%** 와 그 3개 요건을 함께 보여 준다.
- 평가할 요건이 없으면 **산정 대기**로 표시한다.

<br>

## 사용자

| 역할 | 하는 일 |
|---|---|
| 개인 회원 | 신입 개발자·취업 준비생. 공고에 맞춰 경험과 제출본을 점검한다 |
| 기업 회원 | 인사·실무 담당자. 공고를 올리고 자사 공고에 제출된 자료의 근거를 확인한다 |
| 관리자 | 기업 가입을 승인하고 신고를 처리한다 |

<br>

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| 언어 | Java 17 |
| 프레임워크 | Spring Boot 4.2.0 (Web MVC, Data JPA, Security, Validation) |
| 인증 | JWT (jjwt 0.12.6), 개인·기업·관리자 역할 기반 접근 제어 |
| DB | PostgreSQL 16+ (pgvector 0.8+) |
| 연동 | Python FastAPI (요건 추출, RAG 근거 검색, 판정, 첨삭) |
| 비동기 처리 | 작업 큐 + 멀티스레드, 진행 상태는 SSE로 전달 |
| 기타 | Lombok, Gradle |

<br>

## 시스템 구조

![백엔드 구조](proof-backend-structure.png)

- **Spring Boot**: 회원·권한, 공고, 자료·버전, 분석 요청·큐, 결과 저장, 지원 내역
- **FastAPI (Python)**: 원문 추출·OCR, 문단 분할, 임베딩·벡터 검색, 요건 판정, 자기소개서 첨삭
- 분석 요청은 작업 큐에 넣고 대기·분석·완료·실패 상태를 SSE로 보여 준다. 재시도해도 결과가 중복 저장되지 않는다.

<br>

## 패키지 구조

`src/main/java/com/proof/` 아래 기능별 패키지이며, 각 패키지는 `controller / dto / entity / repository / service` 로 나뉩니다.

| 패키지 | 담당 기능 |
|---|---|
| `user` | 회원가입·로그인(JWT 발급), 내 정보, 역할별 권한 |
| `company` | 기업 등록, 관리자 승인·반려 |
| `posting` | 공고 CRUD, 관심 공고, 외부 공고 수집, 요건 추출 연동 |
| `document` | 내 자료 CRUD, 버전 관리, 원문 추출 요청, 문단·출처 저장 |
| `experience` | 경험 공간 관리 (출처 문서 버전·원문 위치 연결) |
| `recommendation` | 공고 추천 요청·결과 |
| `analysis` | 분석 요청·큐·재시도, 요건별 판정·근거, 매칭률, 결과 PDF |
| `coverletter` | 자기소개서 문항 답변, 첨삭 제안 |
| `application` | 지원서 제출(분석 결과 고정), 기업 검토 |
| `report` | 신고 접수·처리 |
| `notification` | 푸시 기기 토큰 관리 |
| `global` | 공통 응답·예외(`common`), 파일 처리(`file`), 보안 설정(`security`) |

<br>

## DB

- 스키마: [`src/main/resources/db/schema.sql`](src/main/resources/db/schema.sql) (테이블 18개)
- 더미 데이터: [`src/main/resources/db/dummy-data-3000.sql`](src/main/resources/db/dummy-data-3000.sql)
- JPA는 `ddl-auto=validate` 로 Entity와 테이블이 맞는지 검사만 하고, 테이블은 `schema.sql` 로 만든다.

| 영역 | 테이블 |
|---|---|
| 회원·기업 | `users`, `companies` |
| 공고 | `postings`, `requirements`, `bookmarks` |
| 자료·경험 | `documents`, `document_versions`, `chunks`, `experience_spaces` |
| 분석 | `recommendations`, `analyses`, `requirement_results`, `evidences` |
| 자기소개서 | `cover_letter_answers`, `revision_suggestions` |
| 지원·운영 | `applications`, `reports`, `push_tokens` |

<br>

## 실행 방법

1. PostgreSQL 16 이상(pgvector 확장 포함)을 켜고 `proof` DB를 만든다. (`CREATE DATABASE proof;`)
2. `src/main/resources/application-local.properties.example` 을 같은 폴더에 `application-local.properties` 로 복사하고 DB 비밀번호와 JWT 키를 넣는다.
   ```bash
   # JWT 키 만들기
   openssl rand -base64 32
   ```
3. 서버를 실행한다.
   ```bash
   ./gradlew bootRun        # Windows: gradlew.bat bootRun
   ```
4. 처음 한 번은 `application-local.properties` 에서 `spring.sql.init.mode=always` 주석을 풀고 실행한다.
   테이블(`db/pgSchema.sql`), 더미 데이터(3000세트), 역할별 테스트 계정(`db/test-accounts.sql`)이 만들어진다.
   이후에는 다시 주석 처리한다 (기본값 `never` — 켤 때마다 데이터를 지우지 않음).

<br>

## 화면

> 핵심 화면 캡처를 `docs/screens/` 폴더에 넣고, 해당 줄의 `<!-- -->` 를 지우면 이미지가 보입니다.

| 내 자료 등록 | 요건별 근거·매칭률 |
|---|---|
| <!-- ![내 자료 등록](docs/screens/documents.png) --> | <!-- ![요건별 근거·매칭률](docs/screens/evidence.png) --> |

| 자기소개서 첨삭 | 기업 제출본 검토 |
|---|---|
| <!-- ![자기소개서 첨삭](docs/screens/cover-letter.png) --> | <!-- ![기업 제출본 검토](docs/screens/company-review.png) --> |

<br>

## 관련 저장소

| 저장소 | 내용 |
|---|---|
| `PROOF_front` | React 웹 화면 (개인·기업·관리자) |
| `PROOF_python` | FastAPI RAG·벡터 검색·첨삭 서버 |
readme 파일 생성
