package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.DeviceRegisterRequest
import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.exception.BusinessException
import com.neulbom.nook.api.global.scheduler.DynamicSchedulerService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.util.Optional
import java.util.UUID

/**
 * DeviceService 단위 테스트.
 * 기기 등록, 조회, MQTT 상태 갱신 로직을 검증합니다.
 */
@ExtendWith(MockitoExtension::class)
class DeviceServiceTest {

    @Mock private lateinit var deviceRepository: DeviceRepository
    @Mock private lateinit var userRepository: UserRepository
    @Mock private lateinit var dynamicSchedulerService: DynamicSchedulerService

    private lateinit var deviceService: DeviceService

    private val userId = UUID.randomUUID()
    private val deviceId = UUID.randomUUID()

    @BeforeEach
    fun setUp() {
        deviceService = DeviceService(deviceRepository, userRepository, dynamicSchedulerService)
    }

    // ── 기기 등록 ──────────────────────────────────────────────────────────

    @Test
    fun `register throws BusinessException when user not found`() {
        // given
        `when`(userRepository.findById(userId)).thenReturn(Optional.empty())

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            deviceService.register(userId, DeviceRegisterRequest("테스트 기기"))
        }
        assertEquals("USER_NOT_FOUND", ex.errorCode)
    }

    @Test
    fun `register creates device with auto-generated device_key`() {
        // given
        val user = User(email = "user@test.com", passwordHash = "hash", nickname = "tester")
        `when`(userRepository.findById(userId)).thenReturn(Optional.of(user))
        `when`(deviceRepository.existsByDeviceKeyAndIsActiveTrue(org.mockito.ArgumentMatchers.anyString())).thenReturn(false)
        `when`(deviceRepository.save(org.mockito.ArgumentMatchers.any(Device::class.java))).thenAnswer { invocation ->
            val device = invocation.arguments[0] as Device
            // Device.id 는 val (null) 이므로 reflection 으로 UUID 주입
            val idField = Device::class.java.getDeclaredField("id")
            idField.isAccessible = true
            idField.set(device, UUID.randomUUID())
            device
        }

        // when
        val response = deviceService.register(userId, DeviceRegisterRequest("베란다 기기"))

        // then
        assertEquals("베란다 기기", response.name)
        assertNotNull(response.deviceKey)
        assertEquals(32, response.deviceKey.length) // UUID 하이픈 제거 = 32자
        assertEquals(DeviceStatus.OFFLINE.name, response.status)
    }

    // ── 기기 조회 ──────────────────────────────────────────────────────────

    @Test
    fun `findByIdAndUserId throws BusinessException when device not found`() {
        // given
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(null)

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            deviceService.findByIdAndUserId(deviceId, userId)
        }
        assertEquals("DEVICE_NOT_FOUND", ex.errorCode)
    }

    @Test
    fun `findAllByUserId returns empty list when no devices`() {
        // given
        `when`(deviceRepository.findAllByUserIdAndIsActiveTrue(userId)).thenReturn(emptyList())

        // when
        val result = deviceService.findAllByUserId(userId)

        // then
        assertEquals(0, result.size)
    }

    // ── MQTT 상태 갱신 ─────────────────────────────────────────────────────

    @Test
    fun `updateStatusById does nothing when device not found`() {
        // given
        `when`(deviceRepository.findById(deviceId)).thenReturn(Optional.empty())

        // when — 예외 없이 종료되어야 함
        deviceService.updateStatusById(deviceId, DeviceStatus.ONLINE)
    }

    @Test
    fun `updateLastSeen sets device to ONLINE when previously OFFLINE`() {
        // given
        val user = User(email = "user@test.com", passwordHash = "hash", nickname = "tester")
        val device = Device(user = user, name = "기기1", deviceKey = "testkey12345678901234567890abcd")
        // 초기 상태는 OFFLINE
        assertEquals(DeviceStatus.OFFLINE.name, device.status)
        `when`(deviceRepository.findById(deviceId)).thenReturn(Optional.of(device))

        // when
        deviceService.updateLastSeen(deviceId)

        // then
        assertEquals(DeviceStatus.ONLINE.name, device.status)
        assertNotNull(device.lastSeenAt)
    }
}
