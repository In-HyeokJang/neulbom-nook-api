-- 기기 소유권 재설계: 탈퇴 후 동일 device_key 재등록 허용
-- 기존 전역 UNIQUE → 활성(is_active=true) 기기만 device_key 고유 (partial unique index)
--
-- 정책:
--   - 탈퇴 시 기기 is_active=false 처리 → 이전 히스토리 보존
--   - 새 사용자가 동일 ESP32 등록 시 새 Device 레코드 생성 (기존과 독립)
--   - 동시에 2명이 동일 device_key 활성 기기 보유 불가

-- 기존 전역 UNIQUE 제약 제거 (V1__init.sql에서 생성된 implicit unique constraint)
ALTER TABLE devices DROP CONSTRAINT IF EXISTS devices_device_key_key;

-- 활성 기기만 device_key 고유 (탈퇴 후 재등록 허용)
CREATE UNIQUE INDEX IF NOT EXISTS uq_devices_device_key_active ON devices(device_key) WHERE is_active = true;

COMMENT ON INDEX uq_devices_device_key_active IS '활성 기기의 device_key 고유 인덱스. is_active=false 기기는 제외하여 탈퇴 후 재등록 허용.';
