# Q-Flow

병원 대기열 예약 서비스의 백엔드 서버입니다. 4명이 함께 만들었고 저는 예약과 대기열을 맡았습니다.

## 기술

Java 17, Spring Boot, JPA, MySQL, Redis, Docker, GitHub Actions

## 주요 기능

- 진료과별 대기 순번 조회와 예약 API를 개발했습니다.
- Redis 분산 락으로 같은 시간대 예약이 중복 저장되지 않게 했습니다.
- 자주 조회하는 진료과 목록을 Redis에 캐싱했습니다.

## 협업

- 기능별 브랜치에서 작업하고 Pull Request로 서로의 코드를 검토했습니다.
- 테스트를 통과한 코드만 main에 합치도록 GitHub Actions를 설정했습니다.
