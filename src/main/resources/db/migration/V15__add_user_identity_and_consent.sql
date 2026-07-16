-- users 테이블에 본인 식별 정보(이름/전화번호) + 약관 동의 이력 추가
--
-- 배경:
--  1) 아이디(이메일) 찾기를 하려면 이메일 외에 사용자를 식별할 정보가 필요하다.
--     기존 users에는 email/nickname 뿐이라 "이메일을 잊은 사용자"를 찾을 방법이 없었다.
--  2) 회원가입 시 필수 약관 동의를 받고, 동의 사실을 검증 가능한 형태로 남겨야 한다.
--
-- 동의를 BOOLEAN이 아닌 TIMESTAMPTZ로 저장하는 이유:
--  분쟁 시 "동의했다"보다 "언제 동의했다"가 증빙 가치가 있다. NULL = 미동의 이므로
--  플래그로서의 역할도 그대로 수행한다(NOT NULL 체크 = 동의 여부).

ALTER TABLE users
    ADD COLUMN name                VARCHAR(50),
    ADD COLUMN phone               VARCHAR(20),
    ADD COLUMN terms_agreed_at     TIMESTAMPTZ,
    ADD COLUMN privacy_agreed_at   TIMESTAMPTZ,
    ADD COLUMN marketing_agreed_at TIMESTAMPTZ;

COMMENT ON COLUMN users.name                IS '실명 — 아이디 찾기 본인 확인용';
COMMENT ON COLUMN users.phone               IS '휴대폰 번호, 숫자만 정규화 저장(예: 01012345678) — 아이디 찾기 본인 확인용';
COMMENT ON COLUMN users.terms_agreed_at     IS '이용약관 동의 시각 (필수, NULL=미동의)';
COMMENT ON COLUMN users.privacy_agreed_at   IS '개인정보 수집·이용 동의 시각 (필수, NULL=미동의)';
COMMENT ON COLUMN users.marketing_agreed_at IS '마케팅 정보 수신 동의 시각 (선택, NULL=미동의)';

-- ──────────────────────────────────────────────────────────────────────────
-- 기존 데이터 처리
-- ──────────────────────────────────────────────────────────────────────────
-- 기존 가입자는 이름/전화번호를 받은 적이 없다. NOT NULL을 걸면 마이그레이션이 깨지므로
-- nullable로 두고, 신규 가입에 대해서만 애플리케이션 레이어에서 필수로 강제한다.
-- (기존 계정은 아이디 찾기 불가 — 마이페이지에서 정보를 채우면 가능해진다.)
--
-- 약관 동의 시각도 소급 적용하지 않는다. 받은 적 없는 동의를 시스템이 임의로
-- "동의함"으로 기록하면 그 자체가 증빙 위조다. 기존 계정은 NULL(미동의)로 남긴다.

-- ──────────────────────────────────────────────────────────────────────────
-- 인덱스
-- ──────────────────────────────────────────────────────────────────────────
-- 아이디 찾기: 이름 + 전화번호로 활성 사용자 조회
CREATE INDEX IF NOT EXISTS idx_users_name_phone
    ON users(name, phone)
    WHERE is_deleted = false;

COMMENT ON INDEX idx_users_name_phone IS '아이디(이메일) 찾기 — 이름+전화번호 본인 확인 조회용';
