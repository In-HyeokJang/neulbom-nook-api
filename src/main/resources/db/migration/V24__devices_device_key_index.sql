-- device_key 조회용 일반 인덱스.
--
-- 배경: device_key 위의 인덱스는 V12 의 **부분(partial) unique 인덱스** 하나뿐이다.
--
--   CREATE UNIQUE INDEX uq_devices_device_key_active ON devices(device_key)
--     WHERE is_active = true;
--
-- Postgres 는 부분 인덱스를 "질의 조건이 인덱스 조건을 함축할 때만" 쓴다.
-- 그런데 `findByDeviceKey` 가 만드는 질의는
--
--   SELECT ... FROM devices WHERE device_key = ?
--
-- 이라 `is_active` 조건이 없다. 그래서 이 인덱스는 쓰이지 못하고 매번 순차 스캔이 된다.
--
-- 하필 이 질의가 도는 자리가 —
--   * MQTT CONNECT 인증 (`/internal/mqtt/auth`) — 기기가 붙을 때마다
--   * `X-Device-Key` 헤더 인증 필터 — 기기 요청마다
--   * claim / 재발급
-- 즉 기기 수에 비례해 가장 자주 도는 경로다. 지금은 행이 적어 티가 나지 않지만,
-- 순차 스캔은 테이블이 커지는 만큼 그대로 느려진다.
--
-- unique 제약은 V12 인덱스가 계속 맡는다(탈퇴 후 재등록 허용 정책). 여기서는 조회 경로만
-- 열어 준다. devices 는 작은 테이블이라 인덱스 하나가 더 붙는 쓰기 비용은 무시할 수준이다.
--
-- CONCURRENTLY 를 쓰지 않은 이유: 이 테이블은 수십 행 규모라 생성이 즉시 끝난다.
-- CONCURRENTLY 는 flyway:noTransaction 이 필요하고 실패 시 무효 인덱스를 남기는데,
-- 그 복잡도를 감수할 만한 크기가 아니다.

CREATE INDEX IF NOT EXISTS idx_devices_device_key ON devices (device_key);

COMMENT ON INDEX idx_devices_device_key IS
    'device_key 조회 경로용(MQTT 인증·기기 헤더 인증·claim). uq_devices_device_key_active 는 부분 인덱스라 is_active 조건 없는 질의에 쓰이지 못한다.';
