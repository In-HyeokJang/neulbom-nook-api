-- 알림 임계값 컬럼 타입을 NUMERIC(5,2) → DOUBLE PRECISION으로 변경
-- Kotlin DeviceSetting 엔티티의 Double 타입과 일치시킴
ALTER TABLE device_settings
    ALTER COLUMN temperature_max   TYPE DOUBLE PRECISION USING temperature_max::DOUBLE PRECISION,
    ALTER COLUMN temperature_min   TYPE DOUBLE PRECISION USING temperature_min::DOUBLE PRECISION,
    ALTER COLUMN soil_moisture_min TYPE DOUBLE PRECISION USING soil_moisture_min::DOUBLE PRECISION,
    ALTER COLUMN humidity_min      TYPE DOUBLE PRECISION USING humidity_min::DOUBLE PRECISION;

COMMENT ON COLUMN device_settings.temperature_max   IS '온도 상한 알림 임계값 (°C, NULL=비활성)';
COMMENT ON COLUMN device_settings.temperature_min   IS '온도 하한 알림 임계값 (°C, NULL=비활성)';
COMMENT ON COLUMN device_settings.soil_moisture_min IS '토양수분 하한 알림 임계값 (%, NULL=비활성)';
COMMENT ON COLUMN device_settings.humidity_min      IS '습도 하한 알림 임계값 (%, NULL=비활성)';
