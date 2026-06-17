-- users 테이블에 nickname, role, is_deleted 컬럼 추가
ALTER TABLE users
    ADD COLUMN nickname   VARCHAR(100),
    ADD COLUMN role       VARCHAR(20) NOT NULL DEFAULT 'USER',
    ADD COLUMN is_deleted BOOLEAN     NOT NULL DEFAULT FALSE;

-- 기존 데이터 nickname 기본값 처리 (이메일 @ 앞부분으로 설정)
UPDATE users SET nickname = split_part(email, '@', 1) WHERE nickname IS NULL;

-- nickname NOT NULL 제약 적용
ALTER TABLE users ALTER COLUMN nickname SET NOT NULL;

COMMENT ON COLUMN users.nickname   IS '서비스 내 표시 이름';
COMMENT ON COLUMN users.role       IS '권한 (USER, ADMIN)';
COMMENT ON COLUMN users.is_deleted IS '소프트 삭제 여부';
