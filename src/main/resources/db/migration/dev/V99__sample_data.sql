-- V99__sample_data.sql
-- 개발/스테이징 확인용 데모 데이터
-- ⚠️  운영 서버에는 실행하지 않도록 주의 (flyway.locations 분리 or docker-compose 환경변수로 제어)
--
-- 데모 계정: demo@nook.com / password1

-- pgcrypto 확장 활성화 (BCrypt 해시 생성에 필요)
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ── 데모 사용자 ──────────────────────────────────────────────────────────────
-- 비밀번호: password1 (BCrypt cost=10 으로 자동 해싱)
INSERT INTO users (email, password_hash, nickname, role, is_deleted, created_at, updated_at)
SELECT 'demo@nook.com',
       crypt('password1', gen_salt('bf', 10)),
       '데모 사용자',
       'USER',
       false,
       NOW(),
       NOW()
WHERE NOT EXISTS (SELECT 1 FROM users WHERE email = 'demo@nook.com');

COMMENT ON TABLE users IS '사용자 계정 정보 테이블';

-- ── 데모 기기 ──────────────────────────────────────────────────────────────
INSERT INTO devices (user_id, device_key, name, zone, status, is_active, created_at, updated_at)
SELECT id,
       'demo0000000000000000000000000000',
       '베란다 기기 (데모)',
       '베란다',
       'OFFLINE',
       true,
       NOW(),
       NOW()
FROM users
WHERE email = 'demo@nook.com'
  AND NOT EXISTS (SELECT 1 FROM devices WHERE device_key = 'demo0000000000000000000000000000');

-- ── 데모 기기 설정 ──────────────────────────────────────────────────────────
INSERT INTO device_settings (device_id, crop_type, water_interval_min, water_duration_sec, is_active, created_at, updated_at)
SELECT d.id,
       '상추',
       60,
       5,
       false,
       NOW(),
       NOW()
FROM devices d
WHERE d.device_key = 'demo0000000000000000000000000000'
  AND NOT EXISTS (SELECT 1 FROM device_settings ds WHERE ds.device_id = d.id);

-- ── 데모 구독 ────────────────────────────────────────────────────────────────
INSERT INTO subscriptions (user_id, plan_type, started_at, expired_at, status, created_at)
SELECT id,
       'FREE',
       NOW(),
       NULL,
       'ACTIVE',
       NOW()
FROM users
WHERE email = 'demo@nook.com'
  AND NOT EXISTS (
    SELECT 1 FROM subscriptions s
                      JOIN users u2 ON s.user_id = u2.id
    WHERE u2.email = 'demo@nook.com'
);
