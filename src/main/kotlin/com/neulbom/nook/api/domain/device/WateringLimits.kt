package com.neulbom.nook.api.domain.device

/**
 * 급수 파라미터의 허용 범위와 그 근거.
 *
 * 이 숫자들은 취향이 아니라 펌웨어 동작에서 도출된 값입니다. 여기서 벗어난 값을 저장하면
 * 화면에 보이는 설정과 기기의 실제 동작이 갈라집니다.
 *
 * Bean Validation 애노테이션은 컴파일 타임 상수만 받으므로 각 DTO는 리터럴을 직접 적습니다.
 * 이 객체는 **그 리터럴의 근거를 한 곳에 모아두고**, 런타임 클램프에 쓰기 위한 것입니다.
 * DTO의 리터럴을 바꿀 때는 여기 값도 함께 바꿔야 합니다.
 */
object WateringLimits {

    /**
     * 1회 급수 시간 상한 (초).
     *
     * 펌웨어 `PUMP_HARD_MAX_MS = 30초`. 그 이상을 보내도 `constrain(dur, 1, 30)`이 잘라내므로,
     * 서버가 더 큰 값을 받아주면 "45초로 저장했는데 30초만 나가는" 조용한 불일치가 생깁니다.
     */
    const val MAX_DURATION_SEC = 30

    /** 1회 급수 시간 하한 (초). */
    const val MIN_DURATION_SEC = 1

    /**
     * 급수 간격 하한 (분).
     *
     * 펌웨어 `PUMP_COOLDOWN = 30분`이고, `pumpStop()`은 **원격 급수에도** `pumpEndedAt`을
     * 갱신합니다. 따라서 급수 간격이 30분 이하면 `updatePump()`의 쿨다운 게이트를 영원히
     * 통과하지 못하고, 그 아래에 있는 무효 급수 판정과 자동급수 잠금이 통째로 죽습니다.
     * 즉 짧은 간격은 과습 문제만이 아니라 **안전장치를 무력화**합니다.
     * 쿨다운(30분)보다 확실히 커야 하므로 60분으로 잡습니다.
     */
    const val MIN_INTERVAL_MIN = 60

    /** 급수 간격 상한 (분) = 24시간. 이보다 길면 스케줄이 사실상 꺼진 것과 같습니다. */
    const val MAX_INTERVAL_MIN = 1440

    /** 저장된 값을 허용 범위로 조정합니다. 기존 데이터를 읽을 때의 마지막 안전망입니다. */
    fun clampDurationSec(v: Int): Int = v.coerceIn(MIN_DURATION_SEC, MAX_DURATION_SEC)

    /** 저장된 값을 허용 범위로 조정합니다. 기존 데이터를 읽을 때의 마지막 안전망입니다. */
    fun clampIntervalMin(v: Int): Int = v.coerceIn(MIN_INTERVAL_MIN, MAX_INTERVAL_MIN)
}
