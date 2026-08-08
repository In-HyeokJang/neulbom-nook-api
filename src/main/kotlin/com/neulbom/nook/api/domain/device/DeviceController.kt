package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.DeviceCommandRequest
import com.neulbom.nook.api.domain.device.dto.DeviceRegisterRequest
import com.neulbom.nook.api.domain.device.dto.DeviceRegisterResponse
import com.neulbom.nook.api.domain.device.dto.DeviceResponse
import com.neulbom.nook.api.global.response.ApiResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse as SwaggerApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.*
import java.util.UUID

/**
 * 기기 등록, 조회, 삭제 및 제어 명령 컨트롤러.
 * 모든 엔드포인트는 JWT Bearer 인증이 필요합니다.
 */
@Tag(name = "Device", description = "기기 등록 / 조회 / 삭제 / 제어")
@RestController
@RequestMapping("/api/v1/devices")
class DeviceController(private val deviceService: DeviceService) {

    /**
     * 새 기기를 등록합니다. device_key는 서버에서 자동 생성됩니다.
     *
     * @param request 기기명
     * @return 등록된 기기 정보 (device_key 최초 전체 반환)
     */
    @Operation(summary = "기기 등록", description = "새 ESP32 기기를 등록합니다. device_key는 자동 생성되며 이 응답에서만 전체 값이 노출됩니다.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "201", description = "등록 성공"),
        SwaggerApiResponse(responseCode = "400", description = "유효성 오류 (VALIDATION_ERROR)"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
    )
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun register(@Valid @RequestBody request: DeviceRegisterRequest): ApiResponse<DeviceRegisterResponse> =
        ApiResponse.ok(deviceService.register(currentUserId(), request))

    /**
     * 현재 사용자의 활성화된 기기 목록을 반환합니다.
     *
     * @return 기기 목록 (device_key 미포함)
     */
    @Operation(summary = "기기 목록 조회", description = "현재 사용자에게 등록된 활성 기기를 반환합니다.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "조회 성공"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
    )
    @GetMapping
    fun listDevices(): ApiResponse<List<DeviceResponse>> =
        ApiResponse.ok(deviceService.findAllByUserId(currentUserId()))

    /**
     * 기기 단건을 조회합니다.
     *
     * @param id 기기 UUID
     * @return 기기 상세 정보 (device_key 미포함)
     */
    @Operation(summary = "기기 단건 조회", description = "ID로 특정 기기를 조회합니다.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "조회 성공"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
        SwaggerApiResponse(responseCode = "404", description = "기기 없음 또는 권한 없음 (DEVICE_NOT_FOUND)"),
    )
    @GetMapping("/{id}")
    fun getDevice(@PathVariable id: UUID): ApiResponse<DeviceResponse> =
        ApiResponse.ok(deviceService.findByIdAndUserId(id, currentUserId()))

    /**
     * 기기를 소프트 삭제합니다 (isActive = false).
     * 연결된 급수 스케줄도 자동 취소됩니다.
     *
     * @param id 삭제할 기기 UUID
     */
    @Operation(summary = "기기 삭제", description = "기기를 비활성화(소프트 삭제)합니다. 연결된 급수 스케줄도 취소됩니다.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "204", description = "삭제 성공"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
        SwaggerApiResponse(responseCode = "404", description = "기기 없음 (DEVICE_NOT_FOUND)"),
    )
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteDevice(@PathVariable id: UUID) =
        deviceService.delete(id, currentUserId())

    /**
     * ESP32 기기로 제어 명령을 발행합니다.
     * MQTT `nook/{deviceId}/command` 토픽으로 JSON 페이로드를 전송합니다.
     *
     * @param id      대상 기기 UUID
     * @param request 명령 요청 (action, duration)
     */
    @Operation(
        summary = "기기 제어 명령",
        description = "MQTT를 통해 ESP32 기기로 제어 명령을 발행합니다. " +
            "급수(`water`)는 쿨다운 10분 · 직전 24시간 누적 180초 / 10회 상한이 적용됩니다.",
    )
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "명령 발행 성공"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
        SwaggerApiResponse(responseCode = "404", description = "기기 없음 (DEVICE_NOT_FOUND)"),
        SwaggerApiResponse(
            responseCode = "429",
            description = "급수 쿨다운 중(WATERING_COOLDOWN) 또는 24시간 상한 초과(WATERING_DAILY_LIMIT)",
        ),
        SwaggerApiResponse(
            responseCode = "503",
            description = "MQTT 비활성화(MQTT_DISABLED) 또는 브로커 발행 실패(MQTT_PUBLISH_FAILED)",
        ),
    )
    @PostMapping("/{id}/command")
    fun sendCommand(
        @PathVariable id: UUID,
        @Valid @RequestBody request: DeviceCommandRequest,
    ): ApiResponse<Nothing> {
        deviceService.sendCommand(id, currentUserId(), request)
        return ApiResponse.ok()
    }

    /** JWT principal에서 현재 로그인 사용자 ID를 추출합니다. */
    private fun currentUserId(): UUID =
        UUID.fromString(SecurityContextHolder.getContext().authentication!!.name)
}
