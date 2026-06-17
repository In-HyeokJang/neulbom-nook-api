-- sensor_data 테이블에 토양수분·조도 컬럼 추가
-- spec v6 및 CLAUDE.md 데이터 사전과 동기화
ALTER TABLE sensor_data
    ADD COLUMN IF NOT EXISTS soil_moisture NUMERIC(5,2),
    ADD COLUMN IF NOT EXISTS light         INTEGER;

COMMENT ON COLUMN sensor_data.soil_moisture IS '토양 수분 (%, 자동급수 트리거 기준)';
COMMENT ON COLUMN sensor_data.light         IS '조도 (lux)';
