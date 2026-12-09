-- =====================================================================
-- 로컬 개발용 테스트 계정 — dummy-data-3000.sql 다음에 실행된다 (application.properties의 spring.sql.init.data-locations)
-- 더미 계정은 비밀번호 해시가 가짜라 로그인이 안 되므로, 역할마다 한 명씩 진짜 BCrypt 해시를 넣는다.
--
--   비밀번호 (네 계정 모두): proof1234!
--
--   역할        이메일                          users.id   비고
--   개인        user0001@example.com             1
--   기업 담당자  hr0001@company.example.com       3001       기업 1 (승인됨)
--   기업 담당자  pending@company.example.com      6002       기업 3001 (승인 대기) — 관리자 승인 · 반려 시험용
--   관리자      admin@proof.example.com          6001
--
-- 개발 · 시연 전용. 배포 서버에서는 spring.sql.init.mode=never라 실행되지 않는다.
-- =====================================================================

-- 기존 더미 계정 3개의 비밀번호를 진짜 해시로 (BCrypt, strength 10)
UPDATE users
SET password_hash = '$2a$10$97EXzCT1/awPXrprSnkMIOwBOl7.OMNJtsurX7gV/gU08M7MftPLy'
WHERE id IN (1, 3001, 6001);

-- 승인 대기 기업 + 그 담당자
INSERT INTO companies (id, name, business_reg_no, industry, reg_cert_file_key, approval_status, review_note, reviewed_at, created_at)
VALUES (3001, '테스트랩스', '999-99-99999', 'IT · 소프트웨어', 'companies/3001/business_reg_cert.pdf', 'PENDING', NULL, NULL, NOW(6));

INSERT INTO users (id, email, password_hash, name, role, company_id, company_role, created_at)
VALUES (6002, 'pending@company.example.com', '$2a$10$97EXzCT1/awPXrprSnkMIOwBOl7.OMNJtsurX7gV/gU08M7MftPLy',
        '대기담당', 'COMPANY', 3001, 'HR', NOW(6));

-- 앞의 dummy-data-3000.sql이 켠 SET autocommit = 0이 같은 연결에 남아 있으므로 직접 확정한다
-- (없으면 이 파일의 변경이 커밋되지 않아 테스트 계정 로그인이 될 때도 있고 안 될 때도 있었다)
COMMIT;
SET autocommit = 1;
