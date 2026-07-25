-- 기기 프로비저닝(claim) 테이블.
-- 관리자가 소유자 없는 기기 정체성(device_key + claim_code)을 사전 발급하고,
-- 사용자는 claim_code로 자기 계정에 기기를 연결(claim)한다.
--
-- 설계: device_key(기기↔서버 인증 비밀, 펌웨어 각인)와 claim_code(사용자 대면 1회성
--       페어링 토큰, 포장/QR)를 분리한다. 포장이 노출돼도 인증 비밀은 새지 않는다.

CREATE TABLE device_provisioning (
    id                UUID         PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_key        VARCHAR(255) NOT NULL UNIQUE,
    claim_code        VARCHAR(32)  NOT NULL UNIQUE,
    batch_label       VARCHAR(100),
    claimed_at        TIMESTAMPTZ,
    claimed_device_id UUID         REFERENCES devices(id),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_device_provisioning_claimed_device_id ON device_provisioning(claimed_device_id);

COMMENT ON TABLE device_provisioning IS '관리자 사전 발급 기기 프로비저닝. claim_code로 사용자가 기기를 소유 연결한다.';
COMMENT ON COLUMN device_provisioning.device_key IS '기기↔서버 인증 비밀(펌웨어 각인). claim 시 devices.device_key로 승계.';
COMMENT ON COLUMN device_provisioning.claim_code IS '사용자 대면 1회성 페어링 코드(정규화: 대문자 영숫자, 혼동문자 제외). claim되면 재사용 불가.';
COMMENT ON COLUMN device_provisioning.batch_label IS '관리자 배치 생성 라벨(선택).';
COMMENT ON COLUMN device_provisioning.claimed_at IS 'claim 완료 일시. NULL이면 미클레임.';
COMMENT ON COLUMN device_provisioning.claimed_device_id IS 'claim 시 생성된 devices.id.';
