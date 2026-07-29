-- 제조 시점에 Device를 미리 생성(주인 미정)하기 위해 user_id NOT NULL 제약을 해제한다.
-- 미claim 기기는 주인이 없고, claim 시 user_id가 채워진다.
ALTER TABLE devices ALTER COLUMN user_id DROP NOT NULL;
