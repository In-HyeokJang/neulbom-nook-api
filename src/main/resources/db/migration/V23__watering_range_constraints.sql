-- 급수 파라미터 허용 범위를 DB 제약으로 못 박는다.
--
-- 배경: V21 이 범위를 벗어난 기존 행을 한 번 정리했지만, 그건 그 시점의 청소일 뿐이다.
--       지금 범위를 지키는 것은 DTO 의 Bean Validation 뿐이라, API 를 거치지 않는 경로
--       (직접 SQL, 배치, 앞으로 추가될 코드)로는 얼마든지 다시 어긋난 값이 들어간다.
--       그리고 어긋난 값은 조용하다 — 화면에는 45초로 보이는데 기기는 30초만 튼다.
--
-- 범위 근거 (WateringLimits.kt 와 같은 값)
--   water_duration_sec 1..30  : 펌웨어 PUMP_HARD_MAX_MS(30초)가 그 이상을 잘라낸다.
--                               더 큰 값은 "저장은 되는데 그대로 동작하지 않는" 거짓말이다.
--   water_interval_min 60..1440: 펌웨어 PUMP_COOLDOWN(30분)보다 짧으면 updatePump 의 쿨다운
--                               게이트를 영영 통과하지 못해 무효급수 판정과 자동급수 잠금이
--                               통째로 죽는다. 과습보다 이쪽이 더 위험하다.

-- 제약을 걸기 전에 한 번 더 맞춘다. V21 이후에 들어온 어긋난 행이 있으면 ALTER 가 실패해
-- 배포 전체가 멈추기 때문이다. 정상 상태라면 이 UPDATE 는 0행을 건드린다.
UPDATE device_settings
SET water_duration_sec = LEAST(GREATEST(water_duration_sec, 1), 30),
    water_interval_min = LEAST(GREATEST(water_interval_min, 60), 1440)
WHERE water_duration_sec NOT BETWEEN 1 AND 30
   OR water_interval_min NOT BETWEEN 60 AND 1440;

UPDATE crop_cycles
SET water_duration_sec = LEAST(GREATEST(water_duration_sec, 1), 30),
    water_interval_min = LEAST(GREATEST(water_interval_min, 60), 1440)
WHERE water_duration_sec NOT BETWEEN 1 AND 30
   OR water_interval_min NOT BETWEEN 60 AND 1440;

ALTER TABLE device_settings
    ADD CONSTRAINT ck_device_settings_water_duration_sec
        CHECK (water_duration_sec BETWEEN 1 AND 30),
    ADD CONSTRAINT ck_device_settings_water_interval_min
        CHECK (water_interval_min BETWEEN 60 AND 1440);

ALTER TABLE crop_cycles
    ADD CONSTRAINT ck_crop_cycles_water_duration_sec
        CHECK (water_duration_sec BETWEEN 1 AND 30),
    ADD CONSTRAINT ck_crop_cycles_water_interval_min
        CHECK (water_interval_min BETWEEN 60 AND 1440);
