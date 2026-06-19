package com.neulbom.nook.api.domain.sensor

import com.neulbom.nook.api.domain.sensor.dto.SensorDataResponse
import com.neulbom.nook.api.domain.sensor.dto.SensorHistoryResponse
import com.neulbom.nook.api.global.response.ApiResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse as SwaggerApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.*
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 센서 데이터 조회 컨트롤러.
 * 모든 엔드포인트는 JWT Bearer 인증이 필요합니다.
 */
@Tag(name = "Sensor", description = "센서 데이터 조회")
@RestController
@RequestMapping("/api/v1/devices/{deviceId}/sensor")
class SensorController(private val sensorService: SensorService) {

    /**
     * 특정 기기의 가장 최신 센서 데이터 1건을 반환합니다.
     * 대시보드 현재값 카드 초기 로드 및 30초 폴링에 사용합니다.
     *
     * @param deviceId 기기 UUID
     * @return 최신 센서 데이터 1건 (데이터 없으면 data=null)
     */
    @Operation(
        summary = "최신 센서 데이터 조회",
        description = "기기의 가장 최근 센서 측정값 1건을 반환합니다. 대시보드 현재값 표시용.",
    )
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "조회 성공 (데이터 없으면 data=null)"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
        SwaggerApiResponse(responseCode = "404", description = "기기 없음 또는 권한 없음 (DEVICE_NOT_FOUND)"),
    )
    @GetMapping("/latest")
    fun getLatestSensorData(
        @PathVariable deviceId: UUID,
    ): ApiResponse<SensorDataResponse?> =
        ApiResponse.ok(sensorService.findLatestByDevice(deviceId, currentUserId()))

    /**
     * 특정 기기의 시간 범위 내 센서 데이터를 조회합니다.
     *
     * @param deviceId 기기 UUID
     * @param from     조회 시작 일시 (ISO-8601, 예: 2026-06-16T00:00:00+09:00)
     * @param to       조회 종료 일시 (ISO-8601)
     * @return 센서 데이터 목록 (최신순)
     */
    @Operation(
        summary = "센서 데이터 조회",
        description = "특정 기기의 시간 범위(from~to) 내 센서 데이터를 최신순으로 반환합니다.",
    )
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "조회 성공"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
        SwaggerApiResponse(responseCode = "404", description = "기기 없음 또는 권한 없음 (DEVICE_NOT_FOUND)"),
    )
    @GetMapping
    fun getSensorData(
        @PathVariable deviceId: UUID,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) from: OffsetDateTime,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) to: OffsetDateTime,
    ): ApiResponse<List<SensorDataResponse>> =
        ApiResponse.ok(sensorService.findByDeviceAndTimeRange(deviceId, currentUserId(), from, to))

    /**
     * 차트용 센서 이력을 조회합니다.
     * 조회 범위가 24h 이내이면 raw 원본을, 초과하면 1시간 집계 평균을 반환합니다.
     *
     * @param deviceId 기기 UUID
     * @param from     조회 시작 일시 (ISO-8601, 예: 2026-06-12T00:00:00+09:00)
     * @param to       조회 종료 일시 (ISO-8601)
     * @return resolution("raw"|"hourly") + 데이터 포인트 목록 (최신순)
     */
    @Operation(
        summary = "차트 이력 조회",
        description = "24h 이내: raw 원본 데이터, 24h 초과: 1시간 집계 평균. nook-web 차트 API 전용.",
    )
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "조회 성공"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
        SwaggerApiResponse(responseCode = "404", description = "기기 없음 또는 권한 없음 (DEVICE_NOT_FOUND)"),
    )
    @GetMapping("/history")
    fun getSensorHistory(
        @PathVariable deviceId: UUID,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) from: OffsetDateTime,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) to: OffsetDateTime,
    ): ApiResponse<SensorHistoryResponse> =
        ApiResponse.ok(sensorService.getHistory(deviceId, currentUserId(), from, to))

    /** JWT principal에서 현재 로그인 사용자 ID를 추출합니다. */
    private fun currentUserId(): UUID =
        UUID.fromString(SecurityContextHolder.getContext().authentication!!.name)
}
