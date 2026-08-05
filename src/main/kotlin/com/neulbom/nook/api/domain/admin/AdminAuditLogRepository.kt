package com.neulbom.nook.api.domain.admin

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface AdminAuditLogRepository : JpaRepository<AdminAuditLog, UUID> {
    fun findAllByOrderByCreatedAtDesc(pageable: Pageable): Page<AdminAuditLog>
    fun findByActionOrderByCreatedAtDesc(action: AuditAction, pageable: Pageable): Page<AdminAuditLog>
}
