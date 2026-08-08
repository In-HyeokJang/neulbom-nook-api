package com.neulbom.nook.api.global.transaction

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.transaction.support.TransactionSynchronizationManager

class AfterCommitTest {

    @AfterEach
    fun clear() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization()
        }
    }

    @Test
    fun `트랜잭션이 없으면 그대로 실행한다`() {
        // 커밋을 기다릴 이유가 없는 자리다. 여기서 조용히 건너뛰면 스케줄이 등록되지 않는다.
        var ran = false

        AfterCommit.execute { ran = true }

        assertTrue(ran)
    }

    @Test
    fun `트랜잭션 안에서는 커밋 전에 실행되지 않는다`() {
        TransactionSynchronizationManager.initSynchronization()
        var ran = false

        AfterCommit.execute { ran = true }

        assertFalse(ran, "커밋 전에 실행되면 롤백됐을 때 되돌릴 수 없는 부수효과만 남는다")
        assertEquals(1, TransactionSynchronizationManager.getSynchronizations().size)
    }

    @Test
    fun `커밋되면 예약한 순서대로 실행된다`() {
        TransactionSynchronizationManager.initSynchronization()
        val executed = mutableListOf<String>()

        AfterCommit.execute { executed += "first" }
        AfterCommit.execute { executed += "second" }

        // 실제 커밋 시 트랜잭션 매니저가 하는 일을 그대로 흉내낸다
        TransactionSynchronizationManager.getSynchronizations().forEach { it.afterCommit() }

        assertEquals(listOf("first", "second"), executed)
    }
}
