-- subscriptions 테이블 스펙 맞춤 재설계
-- 기존: device_id(불필요), plan(→plan_type), expires_at(→expired_at), started_at/status 누락
-- 기존 테이블 삭제 후 재생성 (데이터 없음)
DROP TABLE IF EXISTS subscriptions;

CREATE TABLE subscriptions (
    id         UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id    UUID        NOT NULL REFERENCES users(id),
    plan_type  VARCHAR(20) NOT NULL DEFAULT 'FREE',
    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expired_at TIMESTAMPTZ,
    status     VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_subscriptions_user_id ON subscriptions(user_id);

COMMENT ON TABLE  subscriptions            IS '사용자 구독/요금제 정보';
COMMENT ON COLUMN subscriptions.id         IS '구독 고유 식별자 (PK)';
COMMENT ON COLUMN subscriptions.user_id    IS '사용자 식별자 (FK → users.id)';
COMMENT ON COLUMN subscriptions.plan_type  IS '요금제 (FREE, BASIC, PRO)';
COMMENT ON COLUMN subscriptions.started_at IS '구독 시작 일시';
COMMENT ON COLUMN subscriptions.expired_at IS '구독 만료 일시 (NULL이면 무제한)';
COMMENT ON COLUMN subscriptions.status     IS '구독 상태 (ACTIVE, EXPIRED, CANCELLED)';
COMMENT ON COLUMN subscriptions.created_at IS '생성 일시';

-- 신규 가입자에게 FREE 플랜 자동 생성 트리거는 애플리케이션 레벨에서 처리
