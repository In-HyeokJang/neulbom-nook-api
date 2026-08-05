package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.admin.dto.AdminStatsResponse
import com.neulbom.nook.api.global.response.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** 관리자 대시보드 통계. ADMIN 전용(SecurityConfig가 /admin 하위 경로를 게이트). */
@Tag(name = "Admin Stats", description = "관리자 대시보드 통계")
@RestController
@RequestMapping("/api/v1/admin/stats")
class AdminStatsController(private val adminStatsService: AdminStatsService) {
    @GetMapping
    fun stats(): ApiResponse<AdminStatsResponse> = ApiResponse.ok(adminStatsService.stats())
}
