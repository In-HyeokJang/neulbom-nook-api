-- 급수 파라미터를 새 허용 범위로 정규화한다.
--
-- 배경: DeviceSettingRequest / CropCycleStartRequest 에 상한이 없어(@Min(1) 뿐)
--       범위를 벗어난 값이 이미 저장돼 있을 수 있다. 새 검증은 앞으로 들어오는 요청만
--       막으므로, 기존 행은 여기서 한 번 맞춰준다. 안 맞추면 화면에는 옛 값이 뜨는데
--       저장하려 하면 400 이 나서 사용자가 빠져나갈 수 없다.
--
-- 범위 근거 (WateringLimits.kt 참고)
--   water_duration_sec <= 30 : 펌웨어 PUMP_HARD_MAX_MS(30초)가 그 이상을 잘라내므로,
--                              더 큰 값은 "저장은 되지만 그대로 동작하지 않는" 거짓말이 된다.
--   water_interval_min >= 60 : 펌웨어 PUMP_COOLDOWN(30분)보다 짧으면 updatePump 의 쿨다운
--                              게이트를 영영 통과하지 못해 무효급수 판정과 자동급수 잠금이
--                              통째로 죽는다. 과습보다 이쪽이 더 위험하다.

UPDATE device_settings
SET water_duration_sec = LEAST(water_duration_sec, 30),
    water_interval_min = LEAST(GREATEST(water_interval_min, 60), 1440)
WHERE water_duration_sec > 30
   OR water_interval_min < 60
   OR water_interval_min > 1440;

UPDATE crop_cycles
SET water_duration_sec = LEAST(water_duration_sec, 30),
    water_interval_min = LEAST(GREATEST(water_interval_min, 60), 1440)
WHERE water_duration_sec > 30
   OR water_interval_min < 60
   OR water_interval_min > 1440;
