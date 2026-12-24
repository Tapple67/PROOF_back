# StudyBot

강의 자료를 올리면 질문에 답하고 근거 문단을 함께 보여 주는 챗봇입니다.

## 기술

Python, FastAPI, PostgreSQL, pgvector, LLM API

## 구조

- 문서를 문단으로 나눠 임베딩하고 pgvector에 저장합니다.
- 질문과 가까운 문단 3개를 찾아 LLM에 근거로 전달합니다.
- 질문과 답변을 주고받는 REST API를 FastAPI로 개발했습니다.

## 평가

- 평가 질문 50개로 프롬프트를 비교해 정답률을 62%에서 82%로 높였습니다.
