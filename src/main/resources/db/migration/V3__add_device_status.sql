-- 기기 연결 상태 및 마지막 통신 일시 컬럼 추가
ALTER TABLE devices
    ADD COLUMN status       VARCHAR(20) NOT NULL DEFAULT 'OFFLINE',
    ADD COLUMN last_seen_at TIMESTAMPTZ;

COMMENT ON COLUMN devices.status       IS '기기 연결 상태 (ONLINE, OFFLINE)';
COMMENT ON COLUMN devices.last_seen_at IS 'MQTT 마지막 수신 일시';
