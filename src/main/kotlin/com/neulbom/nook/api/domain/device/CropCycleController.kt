package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.CropCycleResponse
import com.neulbom.nook.api.domain.device.dto.CropCycleStartRequest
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
 * 작물 재배 사이클 컨트롤러.
 * 모든 엔드포인트는 JWT Bearer 인증이 필요합니다.
 */
@Tag(name = "CropCycle", description = "작물 재배 사이클 관리 (시작 / 수확 / 이력)")
@RestController
@RequestMapping("/api/v1/devices/{deviceId}/crops")
class CropCycleController(private val cropCycleService: CropCycleService) {

    /**
     * 새 작물 재배를 시작합니다.
     * 현재 재배 중인 작물이 있으면 자동으로 수확 처리됩니다.
     *
     * @param deviceId 기기 UUID
     * @param request  작물 종류 및 급수 설정
     * @return 생성된 재배 사이클
     */
    @Operation(
        summary = "새 작물 재배 시작",
        description = "기존 재배 중인 작물은 자동 수확 처리 후 새 사이클을 시작합니다.",
    )
    @ApiResponses(
        SwaggerApiResponse(responseCode = "201", description = "재배 시작 성공"),
        SwaggerApiResponse(responseCode = "400", description = "유효성 오류 (cropType 필수, intervalMin/durationSec 1 이상)"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
        SwaggerApiResponse(responseCode = "404", description = "기기 없음 또는 권한 없음 (DEVICE_NOT_FOUND)"),
    )
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun startCrop(
        @PathVariable deviceId: UUID,
        @Valid @RequestBody request: CropCycleStartRequest,
    ): ApiResponse<CropCycleResponse> =
        ApiResponse.ok(cropCycleService.startNewCycle(deviceId, currentUserId(), request))

    /**
     * 현재 재배 중인 작물을 수확 처리합니다.
     *
     * @param deviceId 기기 UUID
     * @return 수확 처리된 재배 사이클
     */
    @Operation(
        summary = "현재 작물 수확",
        description = "재배 중인 작물을 수확 처리(harvestedAt 설정)하고 급수 스케줄을 취소합니다.",
    )
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "수확 성공"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
        SwaggerApiResponse(responseCode = "404", description = "기기 없음 또는 재배 중인 작물 없음 (CROP_CYCLE_NOT_FOUND)"),
    )
    @PatchMapping("/current/harvest")
    fun harvestCrop(
        @PathVariable deviceId: UUID,
    ): ApiResponse<CropCycleResponse> =
        ApiResponse.ok(cropCycleService.harvestCurrent(deviceId, currentUserId()))

    /**
     * 기기의 작물 재배 이력을 최신순으로 조회합니다.
     *
     * @param deviceId 기기 UUID
     * @return 재배 사이클 이력 목록 (최신순)
     */
    @Operation(
        summary = "재배 이력 조회",
        description = "기기의 모든 작물 재배 이력을 재배 시작 일시 내림차순으로 반환합니다.",
    )
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "조회 성공"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
        SwaggerApiResponse(responseCode = "404", description = "기기 없음 또는 권한 없음 (DEVICE_NOT_FOUND)"),
    )
    @GetMapping
    fun getCropHistory(
        @PathVariable deviceId: UUID,
    ): ApiResponse<List<CropCycleResponse>> =
        ApiResponse.ok(cropCycleService.findHistory(deviceId, currentUserId()))

    /** JWT principal에서 현재 로그인 사용자 ID를 추출합니다. */
    private fun currentUserId(): UUID =
        UUID.fromString(SecurityContextHolder.getContext().authentication!!.name)
}
