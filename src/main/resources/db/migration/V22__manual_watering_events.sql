-- 수동 급수 명령 발행 이력.
--
-- 배경: /devices/{id}/command 는 1회 급수 시간(<=30초)만 검증할 뿐, "몇 번 눌렀는가"는
--       보지 않았다. 화면에서 버튼을 20번 누르면 명령 20건이 그대로 나간다. 펌웨어의
--       듀티 회계는 링버퍼 32칸이라 짧은 명령을 반복하면 무력화되고(FW-2), 재부팅하면
--       초기화된다. 즉 지금은 서버·기기 어느 쪽에도 누적 상한이 없다.
--
--       이 테이블은 서버가 쿨다운과 24시간 누적 상한을 판정하기 위한 근거다.
--       기기가 실제로 물을 줬는지(ACK)는 아직 알 수 없다 — 그건 X-1의 몫이고,
--       여기 기록되는 것은 어디까지나 "서버가 명령을 내보냈다"는 사실이다.
--
-- 보존: 판정에 필요한 창은 24시간뿐이지만, 사고 조사(과습·펌프 과열)를 위해 지우지 않는다.
--       정리가 필요해지면 API-15(만료 토큰 정리 배치)와 함께 다룬다.

CREATE TABLE manual_watering_events (
    id           UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id    UUID        NOT NULL REFERENCES devices (id) ON DELETE CASCADE,
    user_id      UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    -- 요청에 duration 이 없으면 펌웨어 기본값(5초)으로 계상한다.
    -- 상한은 WateringLimits.MAX_DURATION_SEC(=펌웨어 PUMP_HARD_MAX_MS)와 같은 값이다.
    duration_sec INTEGER     NOT NULL CHECK (duration_sec BETWEEN 1 AND 30),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 판정 쿼리는 항상 "이 기기의 최근 24시간"이다. 기기별 + 시간 역순 인덱스가 그대로 맞는다.
CREATE INDEX idx_manual_watering_events_device_created
    ON manual_watering_events (device_id, created_at DESC);

COMMENT ON TABLE  manual_watering_events              IS '수동 급수 명령 발행 이력(쿨다운·24시간 누적 상한 판정 근거).';
COMMENT ON COLUMN manual_watering_events.duration_sec IS '요청 duration(초). 미지정 요청은 펌웨어 기본값 5로 계상.';
