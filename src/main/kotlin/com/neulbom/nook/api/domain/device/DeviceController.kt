package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.DeviceRegisterRequest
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
 * 기기 등록 및 조회 컨트롤러.
 * 모든 엔드포인트는 JWT Bearer 인증이 필요합니다.
 */
@Tag(name = "Device", description = "기기 등록 / 조회")
@RestController
@RequestMapping("/api/v1/devices")
class DeviceController(private val deviceService: DeviceService) {

    /**
     * 새 기기를 등록합니다. device_key는 서버에서 자동 생성됩니다.
     *
     * @param request 기기명
     * @return 등록된 기기 정보 (device_key 포함)
     */
    @Operation(summary = "기기 등록", description = "새 ESP32 기기를 등록합니다. device_key는 자동 생성됩니다.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "201", description = "등록 성공"),
        SwaggerApiResponse(responseCode = "400", description = "유효성 오류 (VALIDATION_ERROR)"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
    )
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun register(@Valid @RequestBody request: DeviceRegisterRequest): ApiResponse<DeviceResponse> =
        ApiResponse.ok(deviceService.register(currentUserId(), request))

    /**
     * 현재 사용자의 기기 목록을 반환합니다.
     *
     * @return 기기 목록
     */
    @Operation(summary = "기기 목록 조회", description = "현재 사용자에게 등록된 모든 기기를 반환합니다.")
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
     * @return 기기 상세 정보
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

    /** JWT principal에서 현재 로그인 사용자 ID를 추출합니다. */
    private fun currentUserId(): UUID =
        UUID.fromString(SecurityContextHolder.getContext().authentication!!.name)
}
