package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.admin.dto.AdminAuditLogResponse
import com.neulbom.nook.api.global.response.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/** 관리자 감사로그 조회. ADMIN 전용. */
@Tag(name = "Admin Audit", description = "관리자 감사로그 조회")
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
class AdminAuditLogController(private val adminAuditQueryService: AdminAuditQueryService) {
    @GetMapping
    fun list(
        @RequestParam(required = false) action: String?,
        @PageableDefault(size = 20) pageable: Pageable,
    ): ApiResponse<Page<AdminAuditLogResponse>> = ApiResponse.ok(adminAuditQueryService.list(action, pageable))
}
