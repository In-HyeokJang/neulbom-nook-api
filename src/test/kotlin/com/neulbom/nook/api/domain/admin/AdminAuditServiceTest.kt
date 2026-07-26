package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.domain.PageRequest
import java.util.UUID

class AdminAuditServiceTest : AbstractIntegrationTest() {

    @Autowired private lateinit var auditService: AdminAuditService
    @Autowired private lateinit var repository: AdminAuditLogRepository

    @Test
    fun `record 는 감사 로그 1건을 저장한다`() {
        val targetId = UUID.randomUUID()
        auditService.record(
            adminId = UUID.randomUUID(),
            adminEmail = "admin@nook.com",
            action = AuditAction.USER_SUSPEND,
            targetType = "USER",
            targetId = targetId,
            detail = """{"reason":"test"}""",
            ip = "10.0.0.1",
        )

        // DB가 테스트 간 공유될 수 있으므로 방금 기록한 레코드를 특정해 검증한다.
        val page = repository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 100))
        val log = page.content.first { it.targetId == targetId }
        assertEquals(AuditAction.USER_SUSPEND, log.action)
    }
}
