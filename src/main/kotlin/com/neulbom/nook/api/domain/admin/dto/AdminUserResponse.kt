package com.neulbom.nook.api.domain.admin.dto

import com.neulbom.nook.api.domain.user.User
import java.time.OffsetDateTime
import java.util.UUID

/** 관리자용 사용자 응답 — 소비자용 UserResponse보다 많은 필드(상태/실명/전화) 노출. */
data class AdminUserResponse(
    val id: UUID,
    val email: String,
    val nickname: String,
    val role: String,
    val isActive: Boolean,
    val isDeleted: Boolean,
    val name: String?,
    val phone: String?,
    val createdAt: OffsetDateTime,
) {
    companion object {
        fun from(u: User) = AdminUserResponse(
            id = u.id!!, email = u.email, nickname = u.nickname, role = u.role,
            isActive = u.isActive, isDeleted = u.isDeleted, name = u.name, phone = u.phone,
            createdAt = u.createdAt,
        )
    }
}
