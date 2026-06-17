-- devices 테이블에 zone 컬럼 추가
ALTER TABLE devices
    ADD COLUMN zone VARCHAR(50);

COMMENT ON COLUMN devices.zone IS '기기 설치 구역 (예: 베란다1, 거실)';
