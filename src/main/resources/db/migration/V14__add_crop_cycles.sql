-- 작물 재배 사이클 이력 테이블
-- harvested_at IS NULL = 현재 재배 중, NOT NULL = 수확 완료
CREATE TABLE IF NOT EXISTS crop_cycles (
    id                  UUID         PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id           UUID         NOT NULL REFERENCES devices(id),
    crop_type           VARCHAR(50)  NOT NULL,
    started_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    harvested_at        TIMESTAMPTZ,
    water_interval_min  INTEGER      NOT NULL,
    water_duration_sec  INTEGER      NOT NULL,
    is_active           BOOLEAN      NOT NULL DEFAULT TRUE,
    notes               VARCHAR(500),
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- 기기별 이력 조회 인덱스
CREATE INDEX IF NOT EXISTS idx_crop_cycles_device_id ON crop_cycles(device_id);
-- 현재 재배 중인 사이클 조회 최적화 (harvested_at IS NULL 조건)
CREATE INDEX IF NOT EXISTS idx_crop_cycles_current   ON crop_cycles(device_id) WHERE harvested_at IS NULL;

COMMENT ON TABLE  crop_cycles                         IS '기기별 작물 재배 이력 테이블. harvested_at IS NULL이면 현재 재배 중.';
COMMENT ON COLUMN crop_cycles.id                      IS '재배 사이클 고유 식별자 (PK)';
COMMENT ON COLUMN crop_cycles.device_id               IS '기기 식별자 (FK → devices.id)';
COMMENT ON COLUMN crop_cycles.crop_type               IS '작물 종류 (예: 상추, 바질, 토마토)';
COMMENT ON COLUMN crop_cycles.started_at              IS '재배 시작 일시';
COMMENT ON COLUMN crop_cycles.harvested_at            IS '수확 일시. NULL이면 현재 재배 중.';
COMMENT ON COLUMN crop_cycles.water_interval_min      IS '급수 간격 (분 단위)';
COMMENT ON COLUMN crop_cycles.water_duration_sec      IS '급수 지속 시간 (초 단위)';
COMMENT ON COLUMN crop_cycles.is_active               IS '급수 스케줄러 활성화 여부';
COMMENT ON COLUMN crop_cycles.notes                   IS '재배 메모 (최대 500자)';
COMMENT ON COLUMN crop_cycles.created_at              IS '생성 일시';
COMMENT ON COLUMN crop_cycles.updated_at              IS '수정 일시';
