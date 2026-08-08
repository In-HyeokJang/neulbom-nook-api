package com.neulbom.nook.api.domain.sensor

import com.neulbom.nook.api.global.exception.BusinessException
import org.springframework.http.HttpStatus
import java.time.Duration
import java.time.OffsetDateTime

/**
 * 센서 조회 범위의 상한과 그 근거.
 *
 * 예전에는 `from`/`to` 에 아무 제한이 없었다. `from=2000-01-01&to=2030-01-01` 한 줄이면
 * 서버는 그 구간의 모든 행을 엔티티로 읽어 DTO 로 옮긴 뒤 JSON 으로 만든다. 기기 하나가
 * 30초마다 한 건을 올리므로 2년치면 200만 행이 넘는다. 인증만 통과하면 누구나 자기 기기로
 * 서버 메모리를 바닥낼 수 있었다 — 공격이라기보다 URL 을 잘못 적는 것으로도 일어난다.
 */
object SensorQueryLimits {

    /**
     * raw 조회(`GET /devices/{id}/sensor`)의 최대 범위 = 24시간.
     *
     * 이 시스템은 이미 "24시간을 넘으면 시간별 집계를 본다"는 규칙을 갖고 있다
     * (`SensorService.getHistory`). raw 엔드포인트만 그 규칙 밖에 있을 이유가 없다.
     * 더 긴 구간이 필요하면 `/sensor/history` 가 같은 데이터를 집계해서 준다.
     */
    val MAX_RAW_RANGE: Duration = Duration.ofHours(24)

    /**
     * 차트 이력(`GET /devices/{id}/sensor/history`)의 최대 범위 = 366일.
     *
     * 집계 뷰라 한 시간에 한 점이므로 366일이어도 9천 점 아래다. 화면(최대 7일)보다 훨씬
     * 넉넉하게 두되, 보존 정책(2년)만큼 열어 두지는 않는다 — 그만큼을 한 번에 그리는
     * 화면은 없고, 열어 두면 그게 곧 부하 통로가 된다.
     */
    val MAX_HISTORY_RANGE: Duration = Duration.ofDays(366)

    /**
     * 한 응답에 담을 수 있는 최대 점 개수.
     *
     * 위 범위 상한을 지키면 정상 상황에서는 여기 걸리지 않는다(raw 24시간 ≈ 2,880점,
     * 집계 366일 ≈ 8,784점). 기기가 예상보다 자주 올리는 등 전제가 깨졌을 때를 위한
     * 마지막 방어선이고, 실제로 잘렸다면 그건 로그로 남겨야 하는 사건이다.
     */
    const val MAX_POINTS = 10_000

    /**
     * 조회 구간을 검증한다.
     *
     * @param maxRange 이 조회에 허용된 최대 길이
     * @param hint     너무 길 때 사용자에게 알려줄 대안
     * @throws BusinessException 구간이 뒤집혔거나(400) 너무 길 때(400)
     */
    fun validateRange(from: OffsetDateTime, to: OffsetDateTime, maxRange: Duration, hint: String) {
        if (!from.isBefore(to)) {
            throw BusinessException(
                "INVALID_TIME_RANGE",
                "조회 시작 시각이 종료 시각보다 앞서야 합니다.",
                HttpStatus.BAD_REQUEST,
            )
        }
        val requested = Duration.between(from, to)
        if (requested > maxRange) {
            throw BusinessException(
                "TIME_RANGE_TOO_WIDE",
                "조회 범위가 너무 넓습니다. 최대 ${maxRange.toHours()}시간까지 조회할 수 있습니다. $hint",
                HttpStatus.BAD_REQUEST,
            )
        }
    }
}
