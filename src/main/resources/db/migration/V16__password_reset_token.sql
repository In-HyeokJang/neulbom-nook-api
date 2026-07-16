-- 비밀번호 재설정 토큰
--
-- 흐름: 재설정 요청 → 토큰 발급(메일/로그로 링크 전달) → 토큰 제출 + 새 비밀번호 → 완료
--
-- 보안 설계:
--  1) 토큰 원문을 저장하지 않고 SHA-256 해시만 저장한다. DB가 유출되어도 저장된 값으로는
--     재설정을 수행할 수 없다(refresh_token 테이블과 동일한 사고방식).
--  2) 만료 시각을 둔다(짧게 — 30분 권장). 링크가 메일함에 영구히 남아도 무효화된다.
--  3) used_at 으로 1회용을 강제한다. 이미 쓴 링크의 재사용을 막는다.
--  4) 새 토큰 발급 시 기존 미사용 토큰을 무효화한다(애플리케이션 레이어에서 처리).

CREATE TABLE password_reset_tokens (
    id         UUID         PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id    UUID         NOT NULL REFERENCES users(id),
    token_hash VARCHAR(64)  NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ  NOT NULL,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_password_reset_tokens_user_id ON password_reset_tokens(user_id);

COMMENT ON TABLE  password_reset_tokens            IS '비밀번호 재설정 토큰 (1회용, 만료 있음)';
COMMENT ON COLUMN password_reset_tokens.token_hash IS '토큰 원문의 SHA-256 hex 해시 — 원문은 저장하지 않음';
COMMENT ON COLUMN password_reset_tokens.expires_at IS '만료 시각 — 지나면 사용 불가';
COMMENT ON COLUMN password_reset_tokens.used_at    IS '사용 시각 — NULL이 아니면 이미 사용된 토큰';
