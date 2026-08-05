package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.device.DeviceProvisioningRepository
import com.neulbom.nook.api.domain.device.DeviceRepository
import com.neulbom.nook.api.domain.user.UserRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class AdminStatsServiceTest {
    @Mock lateinit var userRepository: UserRepository
    @Mock lateinit var deviceRepository: DeviceRepository
    @Mock lateinit var provisioningRepository: DeviceProvisioningRepository

    /**
     * ArgumentMatchers.any(Class)는 null을 반환하는데, 대상 파라미터(OffsetDateTime)가
     * 이 저장소에서 선언된 순수 Kotlin 비-null 타입이라 Kotlin이 호출부에 널 체크를 삽입해
     * "any(...) must not be null" NPE가 난다(제네릭 파라미터를 쓰는 save() 등과 달리
     * 구체 타입이라 플랫폼 타입 취급이 안 됨). mockito-kotlin의 any()가 없으므로
     * 제네릭 반환으로 감싸 우회한다.
     */
    private fun <T> anyNotNull(): T {
        ArgumentMatchers.any<T>()
        @Suppress("UNCHECKED_CAST")
        return null as T
    }

    @Test
    fun `stats는 정지수·미등록수를 뺄셈으로 채운다`() {
        val service = AdminStatsService(userRepository, deviceRepository, provisioningRepository)
        `when`(userRepository.countByIsDeletedFalse()).thenReturn(10L)
        `when`(userRepository.countByIsActiveTrueAndIsDeletedFalse()).thenReturn(7L)
        `when`(userRepository.countByCreatedAtAfterAndIsDeletedFalse(anyNotNull())).thenReturn(3L)
        `when`(deviceRepository.countByIsActiveTrue()).thenReturn(4L)
        `when`(provisioningRepository.count()).thenReturn(20L)
        `when`(provisioningRepository.countByClaimedAtIsNotNull()).thenReturn(12L)

        val r = service.stats()
        assertEquals(10L, r.totalUsers); assertEquals(7L, r.activeUsers); assertEquals(3L, r.suspendedUsers)
        assertEquals(4L, r.activeDevices)
        assertEquals(20L, r.provisioningIssued); assertEquals(12L, r.provisioningClaimed); assertEquals(8L, r.provisioningUnclaimed)
        assertEquals(3L, r.recentSignups7d)
    }
}
