package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.admin.dto.AdminUserResponse
import com.neulbom.nook.api.global.response.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import com.neulbom.nook.api.global.web.ClientIpResolver
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** 관리자 사용자 관리 컨트롤러. ADMIN 전용(SecurityConfig가 /admin 하위 경로를 게이트). */
@Tag(name = "Admin User", description = "관리자 사용자 관리")
@RestController
@RequestMapping("/api/v1/admin/users")
class AdminUserController(
    private val adminUserService: AdminUserService,
    // Caddy 뒤라 remoteAddr 은 언제나 프록시 주소다. 그대로 남기면 모든 관리자 작업이
    // 같은 IP에서 일어난 것으로 기록돼, 감사 로그가 아무것도 알려주지 않는다.
    private val clientIpResolver: ClientIpResolver,
) {

    @GetMapping
    fun list(
        @RequestParam(required = false) query: String?,
        @PageableDefault(size = 20) pageable: Pageable,
    ): ApiResponse<Page<AdminUserResponse>> =
        ApiResponse.ok(adminUserService.list(query, pageable))

    @GetMapping("/{id}")
    fun get(@PathVariable id: UUID): ApiResponse<AdminUserResponse> =
        ApiResponse.ok(adminUserService.get(id))

    @PatchMapping("/{id}/role")
    fun changeRole(
        @PathVariable id: UUID,
        @Valid @RequestBody request: com.neulbom.nook.api.domain.admin.dto.RoleChangeRequest,
        httpRequest: jakarta.servlet.http.HttpServletRequest,
    ): ApiResponse<AdminUserResponse> =
        ApiResponse.ok(adminUserService.changeRole(currentAdminId(), id, request.role, clientIpResolver.resolve(httpRequest)))

    @PatchMapping("/{id}/status")
    fun setStatus(
        @PathVariable id: UUID,
        @RequestBody request: com.neulbom.nook.api.domain.admin.dto.StatusChangeRequest,
        httpRequest: jakarta.servlet.http.HttpServletRequest,
    ): ApiResponse<AdminUserResponse> =
        ApiResponse.ok(adminUserService.setActive(currentAdminId(), id, request.active, clientIpResolver.resolve(httpRequest)))

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@PathVariable id: UUID, httpRequest: jakarta.servlet.http.HttpServletRequest) {
        adminUserService.softDelete(currentAdminId(), id, clientIpResolver.resolve(httpRequest))
    }

    /** 비밀번호 강제 초기화 — 대상에게 재설정 메일을 보낸다(임시 비번을 반환하지 않는다). */
    @PostMapping("/{id}/password-reset")
    fun resetPassword(
        @PathVariable id: UUID,
        httpRequest: jakarta.servlet.http.HttpServletRequest,
    ): ApiResponse<com.neulbom.nook.api.domain.admin.dto.PasswordResetTriggerResponse> =
        ApiResponse.ok(adminUserService.resetPassword(currentAdminId(), id, clientIpResolver.resolve(httpRequest)))

    private fun currentAdminId(): UUID =
        UUID.fromString(org.springframework.security.core.context.SecurityContextHolder.getContext().authentication!!.name)
}
