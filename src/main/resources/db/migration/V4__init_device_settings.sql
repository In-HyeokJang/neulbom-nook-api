-- 기기별 급수 스케줄 및 환경 설정 테이블
CREATE TABLE device_settings (
    id                  UUID         PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id           UUID         NOT NULL UNIQUE REFERENCES devices(id),
    crop_type           VARCHAR(50)  NOT NULL,
    water_interval_min  INTEGER      NOT NULL,
    water_duration_sec  INTEGER      NOT NULL,
    is_active           BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_device_settings_device_id ON device_settings(device_id);
CREATE INDEX idx_device_settings_is_active ON device_settings(is_active) WHERE is_active = TRUE;

COMMENT ON TABLE  device_settings                       IS '기기별 급수 스케줄 및 작물 환경 설정';
COMMENT ON COLUMN device_settings.id                    IS '설정 고유 식별자 (PK)';
COMMENT ON COLUMN device_settings.device_id             IS '기기 식별자 (FK → devices.id, 기기당 1개)';
COMMENT ON COLUMN device_settings.crop_type             IS '작물 종류 (예: 상추, 바질, 토마토)';
COMMENT ON COLUMN device_settings.water_interval_min    IS '급수 간격 (분 단위)';
COMMENT ON COLUMN device_settings.water_duration_sec    IS '급수 지속 시간 (초 단위)';
COMMENT ON COLUMN device_settings.is_active             IS '급수 스케줄러 활성화 여부';
COMMENT ON COLUMN device_settings.created_at            IS '생성 일시';
COMMENT ON COLUMN device_settings.updated_at            IS '수정 일시';
