package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.global.exception.BusinessException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import java.util.UUID

@ExtendWith(MockitoExtension::class)
class AdminAuditQueryServiceTest {
    @Mock private lateinit var repository: AdminAuditLogRepository
    private lateinit var service: AdminAuditQueryService

    private val adminId = UUID.randomUUID()
    private val logId = UUID.randomUUID()
    private val pageable = PageRequest.of(0, 20)

    /**
     * ArgumentMatchers.any(Class)는 null을 반환하는데 대상 파라미터가 순수 Kotlin
     * 비-null 타입이면 "any(...) must not be null" NPE가 난다. mockito-kotlin이 없으므로
     * 제네릭 반환으로 감싸 우회한다(AdminStatsServiceTest와 동일 패턴).
     */
    private fun <T> anyNotNull(): T {
        ArgumentMatchers.any<T>()
        @Suppress("UNCHECKED_CAST")
        return null as T
    }

    private fun sampleLog(): AdminAuditLog {
        val log = AdminAuditLog(
            adminId = adminId,
            adminEmail = "admin@test.com",
            action = AuditAction.USER_DELETE,
            targetType = "USER",
            targetId = UUID.randomUUID(),
            detail = null,
            ip = "127.0.0.1",
        )
        injectId(log, logId)
        return log
    }

    @Test
    fun `action이 없으면 findAll을 호출하고 DTO로 매핑한다`() {
        service = AdminAuditQueryService(repository)
        val log = sampleLog()
        `when`(repository.findAllByOrderByCreatedAtDesc(pageable)).thenReturn(PageImpl(listOf(log)))

        val result = service.list(null, pageable)

        verify(repository, never()).findByActionOrderByCreatedAtDesc(anyNotNull(), anyNotNull())
        assertEquals(1, result.content.size)
        assertEquals("USER_DELETE", result.content[0].action)
        assertEquals("admin@test.com", result.content[0].adminEmail)
    }

    @Test
    fun `action이 blank이면 findAll을 호출한다`() {
        service = AdminAuditQueryService(repository)
        val log = sampleLog()
        `when`(repository.findAllByOrderByCreatedAtDesc(pageable)).thenReturn(PageImpl(listOf(log)))

        val result = service.list("  ", pageable)

        verify(repository, never()).findByActionOrderByCreatedAtDesc(anyNotNull(), anyNotNull())
        assertEquals("USER_DELETE", result.content[0].action)
    }

    @Test
    fun `action이 있으면 findByAction을 호출하고 DTO로 매핑한다`() {
        service = AdminAuditQueryService(repository)
        val log = sampleLog()
        `when`(repository.findByActionOrderByCreatedAtDesc(AuditAction.USER_DELETE, pageable))
            .thenReturn(PageImpl(listOf(log)))

        val result = service.list("USER_DELETE", pageable)

        verify(repository, never()).findAllByOrderByCreatedAtDesc(anyNotNull())
        assertEquals(1, result.content.size)
        assertEquals("USER_DELETE", result.content[0].action)
        assertEquals("admin@test.com", result.content[0].adminEmail)
    }

    @Test
    fun `알 수 없는 action이면 BusinessException을 던진다`() {
        service = AdminAuditQueryService(repository)

        val ex = assertThrows<BusinessException> {
            service.list("NOT_A_REAL_ACTION", pageable)
        }
        assertEquals("INVALID_ACTION", ex.errorCode)
    }

    /** AdminAuditLog.id(val, null default)에 UUID를 직접 주입한다. JPA가 없는 단위 테스트용 헬퍼. */
    private fun injectId(log: AdminAuditLog, id: UUID) {
        val idField = AdminAuditLog::class.java.getDeclaredField("id")
        idField.isAccessible = true
        idField.set(log, id)
    }
}
