package com.neulbom.nook.api.domain.admin

import com.fasterxml.jackson.databind.ObjectMapper
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.domain.PageRequest
import java.util.UUID

/**
 * 감사 로그가 저장되고 최신순으로 조회되는지, JSONB detail이 왕복되는지 검증한다.
 */
class AdminAuditLogRepositoryTest : AbstractIntegrationTest() {

    @Autowired private lateinit var repository: AdminAuditLogRepository

    @Test
    fun `감사 로그를 저장하고 최신순 조회로 되찾는다`() {
        val adminId = UUID.randomUUID()
        val targetId = UUID.randomUUID()
        repository.save(
            AdminAuditLog(
                adminId = adminId,
                adminEmail = "admin@nook.com",
                action = AuditAction.USER_ROLE_CHANGE,
                targetType = "USER",
                targetId = targetId,
                detail = """{"before":"USER","after":"ADMIN"}""",
                ip = "127.0.0.1",
            ),
        )

        // DB가 테스트 간 공유될 수 있으므로 전체 개수 대신 방금 저장한 레코드를 특정해 검증한다.
        val page = repository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 100))
        val log = page.content.first { it.targetId == targetId }

        assertEquals(AuditAction.USER_ROLE_CHANGE, log.action)
        assertEquals(adminId, log.adminId)
        val mapper = ObjectMapper()
        assertEquals(
            mapper.readTree("""{"before":"USER","after":"ADMIN"}"""),
            mapper.readTree(log.detail!!),
        )
    }
}
