package com.neulbom.nook.api.domain.admin.dto

import com.neulbom.nook.api.domain.admin.AdminAuditLog
import java.time.OffsetDateTime
import java.util.UUID

data class AdminAuditLogResponse(
    val id: UUID,
    val adminEmail: String,
    val action: String,
    val targetType: String?,
    val targetId: UUID?,
    val detail: String?,
    val ip: String?,
    val createdAt: OffsetDateTime,
) {
    companion object {
        fun from(l: AdminAuditLog) = AdminAuditLogResponse(
            id = l.id!!, adminEmail = l.adminEmail, action = l.action.name,
            targetType = l.targetType, targetId = l.targetId, detail = l.detail, ip = l.ip, createdAt = l.createdAt,
        )
    }
}
