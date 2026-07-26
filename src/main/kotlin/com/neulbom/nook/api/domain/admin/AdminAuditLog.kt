package com.neulbom.nook.api.domain.admin

import jakarta.persistence.*
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 관리자 감사 로그 엔티티(불변). 생성만 하고 수정하지 않는다.
 */
@Entity
@Table(name = "admin_audit_logs")
class AdminAuditLog(
    @Column(name = "admin_id", nullable = false)
    val adminId: UUID,

    @Column(name = "admin_email", nullable = false)
    val adminEmail: String,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    val action: AuditAction,

    @Column(name = "target_type", length = 30)
    val targetType: String? = null,

    @Column(name = "target_id")
    val targetId: UUID? = null,

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    val detail: String? = null,

    @Column(length = 45)
    val ip: String? = null,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: OffsetDateTime = OffsetDateTime.now()
}
