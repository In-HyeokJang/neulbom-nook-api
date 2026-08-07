package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.DeviceCommandRequest
import com.neulbom.nook.api.domain.device.dto.DeviceRegisterRequest
import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.exception.BusinessException
import com.neulbom.nook.api.global.mqtt.MqttPublishException
import com.neulbom.nook.api.global.mqtt.MqttPublisher
import com.neulbom.nook.api.global.scheduler.DynamicSchedulerService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.contains
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.http.HttpStatus
import java.time.OffsetDateTime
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
    @Mock private lateinit var manualWateringEventRepository: ManualWateringEventRepository
    @Mock private lateinit var mqttPublisher: MqttPublisher

    private lateinit var deviceService: DeviceService

    private val userId = UUID.randomUUID()
    private val deviceId = UUID.randomUUID()

    @BeforeEach
    fun setUp() {
        deviceService = DeviceService(
            deviceRepository,
            userRepository,
            dynamicSchedulerService,
            manualWateringEventRepository,
        )
    }

    /**
     * mqttPublisher 는 `@Autowired(required = false)` 필드라 생성자로 넣을 수 없다.
     * 급수 상한 테스트는 MQTT 가 살아 있는 상황을 전제하므로 여기서 주입한다.
     */
    private fun injectMqttPublisher() {
        val field = DeviceService::class.java.getDeclaredField("mqttPublisher")
        field.isAccessible = true
        field.set(deviceService, mqttPublisher)
    }

    /** 소유권 검증을 통과하는 기기 하나를 만들어 잠금 조회에 물려 놓는다. */
    private fun givenOwnedDevice(): Device {
        val user = User(email = "user@test.com", passwordHash = "hash", nickname = "tester")
        val device = Device(user = user, name = "기기1", deviceKey = "testkey12345678901234567890abcd")
        val idField = Device::class.java.getDeclaredField("id")
        idField.isAccessible = true
        idField.set(device, deviceId)
        `when`(deviceRepository.findByIdAndUserIdForUpdate(deviceId, userId)).thenReturn(device)
        return device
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

    // ── 수동 급수 상한 (API-3) ─────────────────────────────────────────────

    @Test
    fun `sendCommand publishes water and records the event when under all limits`() {
        // given — 이력 없음(첫 급수)
        injectMqttPublisher()
        givenOwnedDevice()
        `when`(manualWateringEventRepository.findLastCreatedAt(deviceId)).thenReturn(null)
        `when`(manualWateringEventRepository.countByDeviceIdAndCreatedAtGreaterThanEqual(eq(deviceId), any()))
            .thenReturn(0L)
        `when`(manualWateringEventRepository.sumDurationSecSince(eq(deviceId), any())).thenReturn(0L)

        // when
        deviceService.sendCommand(deviceId, userId, DeviceCommandRequest(action = "water", duration = 10))

        // then — 이력 1건과 발행 1건
        val saved = ArgumentCaptor.forClass(ManualWateringEvent::class.java)
        verify(manualWateringEventRepository).save(saved.capture())
        assertEquals(10, saved.value.durationSec)
        assertEquals(deviceId, saved.value.deviceId)
        verify(mqttPublisher).publishCommand(eq(deviceId), contains("\"action\":\"water\""))
    }

    @Test
    fun `sendCommand rejects water within cooldown`() {
        // given — 1분 전에 급수함 (쿨다운 10분)
        injectMqttPublisher()
        givenOwnedDevice()
        `when`(manualWateringEventRepository.findLastCreatedAt(deviceId))
            .thenReturn(OffsetDateTime.now().minusMinutes(1))

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            deviceService.sendCommand(deviceId, userId, DeviceCommandRequest(action = "water", duration = 10))
        }
        assertEquals("WATERING_COOLDOWN", ex.errorCode)
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.status)
        // 막았으면 물은 나가지 않아야 하고 장부에도 남지 않아야 한다
        verifyNoInteractions(mqttPublisher)
        verify(manualWateringEventRepository, never()).save(any(ManualWateringEvent::class.java))
    }

    @Test
    fun `sendCommand rejects water when 24h duration budget would be exceeded`() {
        // given — 쿨다운은 지났지만 누적 175초 사용, 10초를 더 하면 상한(180초) 초과
        injectMqttPublisher()
        givenOwnedDevice()
        `when`(manualWateringEventRepository.findLastCreatedAt(deviceId))
            .thenReturn(OffsetDateTime.now().minusHours(2))
        `when`(manualWateringEventRepository.countByDeviceIdAndCreatedAtGreaterThanEqual(eq(deviceId), any()))
            .thenReturn(5L)
        `when`(manualWateringEventRepository.sumDurationSecSince(eq(deviceId), any())).thenReturn(175L)

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            deviceService.sendCommand(deviceId, userId, DeviceCommandRequest(action = "water", duration = 10))
        }
        assertEquals("WATERING_DAILY_LIMIT", ex.errorCode)
        verifyNoInteractions(mqttPublisher)
    }

    @Test
    fun `sendCommand rejects water when 24h count budget is used up`() {
        // given — 누적 시간은 남았지만 횟수(10회)를 다 씀. 1초짜리 연타 우회를 막는 축이다.
        injectMqttPublisher()
        givenOwnedDevice()
        `when`(manualWateringEventRepository.findLastCreatedAt(deviceId))
            .thenReturn(OffsetDateTime.now().minusHours(2))
        `when`(manualWateringEventRepository.countByDeviceIdAndCreatedAtGreaterThanEqual(eq(deviceId), any()))
            .thenReturn(WateringLimits.MANUAL_DAILY_MAX_COUNT.toLong())

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            deviceService.sendCommand(deviceId, userId, DeviceCommandRequest(action = "water", duration = 1))
        }
        assertEquals("WATERING_DAILY_LIMIT", ex.errorCode)
        verifyNoInteractions(mqttPublisher)
    }

    @Test
    fun `sendCommand propagates publish failure instead of reporting success`() {
        // given — 상한은 모두 통과하지만 브로커 발행이 실패한다
        injectMqttPublisher()
        givenOwnedDevice()
        `when`(manualWateringEventRepository.findLastCreatedAt(deviceId)).thenReturn(null)
        `when`(manualWateringEventRepository.countByDeviceIdAndCreatedAtGreaterThanEqual(eq(deviceId), any()))
            .thenReturn(0L)
        `when`(manualWateringEventRepository.sumDurationSecSince(eq(deviceId), any())).thenReturn(0L)
        org.mockito.Mockito.doThrow(MqttPublishException("nook/$deviceId/command"))
            .`when`(mqttPublisher).publishCommand(eq(deviceId), org.mockito.ArgumentMatchers.anyString())

        // when & then — 예외가 밖으로 나가야 트랜잭션이 롤백되고(급수 이력 취소) 503이 나간다.
        // 삼키면 물은 안 나갔는데 200 + "명령을 보냈습니다"가 되고, 상한만 축낸다.
        assertThrows(MqttPublishException::class.java) {
            deviceService.sendCommand(deviceId, userId, DeviceCommandRequest(action = "water", duration = 10))
        }
    }

    @Test
    fun `sendCommand does not throttle non-watering actions`() {
        // given — 조명은 펌프를 돌리지 않으므로 상한 대상이 아니다
        injectMqttPublisher()
        val user = User(email = "user@test.com", passwordHash = "hash", nickname = "tester")
        val device = Device(user = user, name = "기기1", deviceKey = "testkey12345678901234567890abcd")
        val idField = Device::class.java.getDeclaredField("id")
        idField.isAccessible = true
        idField.set(device, deviceId)
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(device)

        // when
        deviceService.sendCommand(deviceId, userId, DeviceCommandRequest(action = "light_on"))

        // then — 급수 이력은 건드리지 않는다
        verifyNoInteractions(manualWateringEventRepository)
        verify(mqttPublisher).publishCommand(eq(deviceId), contains("\"action\":\"light_on\""))
    }
}
