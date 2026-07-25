package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.AdminDeviceCreateRequest
import com.neulbom.nook.api.domain.device.dto.AdminProvisioningResponse
import com.neulbom.nook.api.global.response.ApiResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/**
 * 관리자 기기 프로비저닝 컨트롤러.
 * ADMIN 롤 전용 — SecurityConfig에서 admin 경로를 ROLE_ADMIN으로 게이트한다.
 */
@Tag(name = "Admin Device", description = "관리자 기기 사전 발급(프로비저닝)")
@RestController
@RequestMapping("/api/v1/admin/devices")
class AdminDeviceController(private val provisioningService: ProvisioningService) {

    /**
     * 기기 정체성(device_key + claim_code)을 배치로 사전 발급합니다.
     *
     * @param request 생성 수 및 배치 라벨
     * @return 발급된 (device_key, claim_code) 목록 — 이 응답에서만 전체 노출
     */
    @Operation(
        summary = "기기 사전 발급",
        description = "관리자가 소유자 없는 기기 정체성을 배치로 생성합니다. device_key는 펌웨어 플래시용, claim_code는 사용자 등록용입니다.",
    )
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createBatch(
        @Valid @RequestBody request: AdminDeviceCreateRequest,
    ): ApiResponse<List<AdminProvisioningResponse>> =
        ApiResponse.ok(provisioningService.createBatch(request.count, request.batchLabel))
}
