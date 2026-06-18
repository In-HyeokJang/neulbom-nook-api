-- 기기 설정 테이블에 알림 임계값 컬럼 추가
-- NULL이면 해당 항목의 알림을 사용하지 않음
ALTER TABLE device_settings
    ADD COLUMN IF NOT EXISTS temperature_max   NUMERIC(5,2) NULL,
    ADD COLUMN IF NOT EXISTS temperature_min   NUMERIC(5,2) NULL,
    ADD COLUMN IF NOT EXISTS soil_moisture_min NUMERIC(5,2) NULL,
    ADD COLUMN IF NOT EXISTS humidity_min      NUMERIC(5,2) NULL;

COMMENT ON COLUMN device_settings.temperature_max   IS '온도 상한 알림 임계값 (°C, NULL=비활성)';
COMMENT ON COLUMN device_settings.temperature_min   IS '온도 하한 알림 임계값 (°C, NULL=비활성)';
COMMENT ON COLUMN device_settings.soil_moisture_min IS '토양수분 하한 알림 임계값 (%, NULL=비활성)';
COMMENT ON COLUMN device_settings.humidity_min      IS '습도 하한 알림 임계값 (%, NULL=비활성)';
