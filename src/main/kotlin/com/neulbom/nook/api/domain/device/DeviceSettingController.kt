package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.DeviceSettingRequest
import com.neulbom.nook.api.domain.device.dto.DeviceSettingResponse
import com.neulbom.nook.api.global.response.ApiResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse as SwaggerApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.*
import java.util.UUID

/**
 * 기기 설정(급수 스케줄) 조회 및 저장 컨트롤러.
 * 모든 엔드포인트는 JWT Bearer 인증이 필요합니다.
 */
@Tag(name = "DeviceSetting", description = "기기 급수 스케줄 설정 조회/저장")
@RestController
@RequestMapping("/api/v1/devices/{deviceId}/settings")
class DeviceSettingController(private val deviceSettingService: DeviceSettingService) {

    /**
     * 특정 기기의 급수 스케줄 설정을 조회합니다.
     *
     * @param deviceId 기기 UUID
     * @return 기기 설정 정보
     */
    @Operation(summary = "기기 설정 조회", description = "기기의 작물 종류 및 급수 스케줄 설정을 반환합니다.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "조회 성공"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
        SwaggerApiResponse(responseCode = "404", description = "기기 또는 설정 없음 (DEVICE_NOT_FOUND / SETTING_NOT_FOUND)"),
    )
    @GetMapping
    fun getSettings(@PathVariable deviceId: UUID): ApiResponse<DeviceSettingResponse> =
        ApiResponse.ok(deviceSettingService.findByDeviceId(deviceId, currentUserId()))

    /**
     * 기기 설정을 저장하거나 수정합니다 (Upsert).
     * 기존 설정이 없으면 생성, 있으면 수정합니다.
     * 저장과 동시에 급수 스케줄러가 자동으로 등록/변경됩니다.
     *
     * @param deviceId 기기 UUID
     * @param request  설정 요청 (작물 종류, 급수 간격, 급수 시간, 활성화 여부)
     * @return 저장된 설정 정보
     */
    @Operation(summary = "기기 설정 저장", description = "기기 설정을 저장하거나 수정합니다. 설정 저장 시 급수 스케줄러가 자동 연동됩니다.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "저장 성공"),
        SwaggerApiResponse(responseCode = "400", description = "유효성 오류 (VALIDATION_ERROR)"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
        SwaggerApiResponse(responseCode = "404", description = "기기 없음 (DEVICE_NOT_FOUND)"),
    )
    @PutMapping
    fun upsertSettings(
        @PathVariable deviceId: UUID,
        @Valid @RequestBody request: DeviceSettingRequest,
    ): ApiResponse<DeviceSettingResponse> =
        ApiResponse.ok(deviceSettingService.upsert(deviceId, currentUserId(), request))

    /** JWT principal에서 현재 로그인 사용자 ID를 추출합니다. */
    private fun currentUserId(): UUID =
        UUID.fromString(SecurityContextHolder.getContext().authentication!!.name)
}
