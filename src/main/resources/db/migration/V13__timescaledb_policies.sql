-- flyway:noTransaction
-- TimescaleDB 데이터 관리 정책
-- 연속 집계 뷰(CREATE MATERIALIZED VIEW WITH timescaledb.continuous)는
-- 트랜잭션 블록 내에서 실행 불가 → flyway:noTransaction 필수
--
-- 1. 청크 압축 (7일 이상 데이터 자동 압축 — 약 90% 저장공간 절약)
-- 2. 보존 정책 (2년 이후 자동 삭제 — AI 학습 데이터 고려)
-- 3. 시간별 집계 뷰 (차트 조회 최적화 — 대량 원본 데이터 대신 집계값 사용)

-- ──────────────────────────────────────────────────────────
-- 1. 압축 설정
-- ──────────────────────────────────────────────────────────
ALTER TABLE sensor_data SET (
    timescaledb.compress,
    timescaledb.compress_segmentby = 'device_id',
    timescaledb.compress_orderby   = 'time DESC'
);

-- 7일 이상 지난 청크 자동 압축 (매일 실행)
SELECT add_compression_policy('sensor_data', INTERVAL '7 days', if_not_exists => true);

-- ──────────────────────────────────────────────────────────
-- 2. 보존 정책 (2년 = 730일)
-- ──────────────────────────────────────────────────────────
-- AI 기능 고려: 작물 재배 주기 데이터 확보를 위해 2년 보존
-- 유료 구독자에게 더 긴 보존 기간 제공 예정 (Phase 6+)
SELECT add_retention_policy('sensor_data', INTERVAL '730 days', if_not_exists => true);

-- ──────────────────────────────────────────────────────────
-- 3. 시간별 집계 연속 뷰 (차트 API 성능 최적화)
-- ──────────────────────────────────────────────────────────
-- WITH NO DATA: 즉시 채우지 않고 정책에 의해 자동 갱신
-- 예: 30일 차트 = 720행 (raw: 최대 86,400행/기기)
CREATE MATERIALIZED VIEW IF NOT EXISTS sensor_data_hourly
WITH (timescaledb.continuous) AS
SELECT
    time_bucket('1 hour', time)      AS bucket,
    device_id,
    AVG(temperature)::NUMERIC(5,2)   AS avg_temperature,
    AVG(humidity)::NUMERIC(5,2)      AS avg_humidity,
    AVG(soil_moisture)::NUMERIC(5,2) AS avg_soil_moisture,
    AVG(light)::INTEGER              AS avg_light,
    AVG(co2)::NUMERIC(7,2)           AS avg_co2,
    COUNT(*)                         AS data_count
FROM sensor_data
GROUP BY 1, 2
WITH NO DATA;

-- 집계 뷰 자동 갱신 (1시간마다, 1~3시간 지연 허용)
SELECT add_continuous_aggregate_policy(
    'sensor_data_hourly',
    start_offset      => INTERVAL '3 hours',
    end_offset        => INTERVAL '1 hour',
    schedule_interval => INTERVAL '1 hour',
    if_not_exists     => true
);

-- sensor_data_hourly: 시간별 센서 데이터 평균 집계 (차트 API 성능 최적화 + AI 학습 기반 데이터)
-- TimescaleDB continuous aggregate는 COMMENT ON MATERIALIZED VIEW 불가 → SQL 주석으로 대체
-- 30분 이하 범위는 raw sensor_data 직접 조회, 이상은 이 뷰 사용 권장
