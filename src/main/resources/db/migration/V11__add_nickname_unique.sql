-- 닉네임 고유 제약 추가
-- 게시판/커뮤니티에서 사용자 식별에 사용되므로 활성 사용자 닉네임은 고유해야 함
-- 탈퇴(is_deleted=true)한 사용자의 닉네임은 재사용 가능하도록 partial unique index 적용

-- 기존 중복 닉네임 처리 (샘플 데이터 보호)
DO $$
DECLARE
    dup RECORD;
    seq INT;
    uid UUID;
BEGIN
    FOR dup IN (
        SELECT nickname
        FROM users
        WHERE is_deleted = false
        GROUP BY nickname
        HAVING COUNT(*) > 1
    ) LOOP
        seq := 2;
        FOR uid IN (
            SELECT id FROM users
            WHERE nickname = dup.nickname AND is_deleted = false
            ORDER BY created_at
            OFFSET 1
        ) LOOP
            UPDATE users SET nickname = dup.nickname || '_' || seq WHERE id = uid;
            seq := seq + 1;
        END LOOP;
    END LOOP;
END $$;

-- 활성 사용자만 닉네임 고유 (탈퇴자 닉네임 재사용 허용)
CREATE UNIQUE INDEX IF NOT EXISTS uq_users_nickname_active ON users(nickname) WHERE is_deleted = false;

COMMENT ON INDEX uq_users_nickname_active IS '활성 사용자 닉네임 고유 인덱스 (게시판 사용자 식별용, 탈퇴자 닉네임 재사용 허용)';
