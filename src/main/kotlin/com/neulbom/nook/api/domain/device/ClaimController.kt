package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.DeviceClaimRequest
import com.neulbom.nook.api.domain.device.dto.DeviceResponse
import com.neulbom.nook.api.global.response.ApiResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/**
 * 기기 claim(소유 연결) 컨트롤러.
 * 로그인 사용자가 claim code로 기기를 자기 계정에 연결한다.
 * DeviceController를 건드리지 않기 위해 별도 컨트롤러로 분리(경로 충돌 없음: POST /devices/claim).
 */
@Tag(name = "Device Claim", description = "기기 소유 연결(claim)")
@RestController
@RequestMapping("/api/v1/devices")
class ClaimController(private val provisioningService: ProvisioningService) {

    /**
     * claim code로 기기를 현재 사용자에 연결합니다.
     *
     * @param request claim code + 선택 기기명
     * @return 연결된 기기 정보 (device_key 마스킹)
     */
    @Operation(
        summary = "기기 등록(claim)",
        description = "포장/QR의 claim code로 기기를 내 계정에 연결합니다. 사용자는 raw device_key를 보지 않습니다.",
    )
    @PostMapping("/claim")
    fun claim(@Valid @RequestBody request: DeviceClaimRequest): ApiResponse<DeviceResponse> {
        val userId = UUID.fromString(SecurityContextHolder.getContext().authentication!!.name)
        return ApiResponse.ok(provisioningService.claim(userId, request.code, request.name))
    }
}
