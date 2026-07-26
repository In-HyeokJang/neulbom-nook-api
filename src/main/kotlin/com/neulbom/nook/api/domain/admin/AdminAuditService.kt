package com.neulbom.nook.api.domain.admin

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * 관리자 변경 작업을 감사 로그로 기록한다. Plan 2의 관리자 API가 각 변경 직후 호출한다.
 */
@Service
class AdminAuditService(
    private val repository: AdminAuditLogRepository,
) {
    @Transactional
    fun record(
        adminId: UUID,
        adminEmail: String,
        action: AuditAction,
        targetType: String? = null,
        targetId: UUID? = null,
        detail: String? = null,
        ip: String? = null,
    ) {
        repository.save(
            AdminAuditLog(
                adminId = adminId,
                adminEmail = adminEmail,
                action = action,
                targetType = targetType,
                targetId = targetId,
                detail = detail,
                ip = ip,
            ),
        )
    }
}
