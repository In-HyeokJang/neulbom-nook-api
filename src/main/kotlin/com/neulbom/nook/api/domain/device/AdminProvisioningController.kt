package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.AdminProvisioningListItem
import com.neulbom.nook.api.domain.device.dto.ReissueResponse
import com.neulbom.nook.api.global.response.ApiResponse
import com.neulbom.nook.api.global.web.ClientIpResolver
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** 관리자 기기 관리(프로비저닝 현황). ADMIN 전용 — SecurityConfig가 admin 하위 경로를 게이트한다. */
@Tag(name = "Admin Provisioning", description = "관리자 기기 관리 목록/재발급")
@RestController
@RequestMapping("/api/v1/admin/provisionings")
class AdminProvisioningController(
    private val provisioningQueryService: ProvisioningQueryService,
    private val provisioningService: ProvisioningService,
    // Caddy 뒤라 remoteAddr 은 프록시 주소다. 감사 로그에는 실제 관리자 IP가 남아야 한다.
    private val clientIpResolver: ClientIpResolver,
) {
    @GetMapping
    fun list(
        @RequestParam(required = false) query: String?,
        @RequestParam(required = false) status: String?,
        @PageableDefault(size = 20) pageable: Pageable,
    ): ApiResponse<Page<AdminProvisioningListItem>> =
        ApiResponse.ok(provisioningQueryService.list(query, status, pageable))

    @PostMapping("/{id}/reissue")
    fun reissue(@PathVariable id: UUID, httpRequest: HttpServletRequest): ApiResponse<ReissueResponse> =
        ApiResponse.ok(provisioningService.reissue(currentAdminId(), id, clientIpResolver.resolve(httpRequest)))

    private fun currentAdminId(): UUID =
        UUID.fromString(SecurityContextHolder.getContext().authentication!!.name)
}
