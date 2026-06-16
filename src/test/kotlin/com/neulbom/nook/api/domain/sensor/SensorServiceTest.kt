package com.neulbom.nook.api.domain.sensor

import com.neulbom.nook.api.domain.device.Device
import com.neulbom.nook.api.domain.device.DeviceRepository
import com.neulbom.nook.api.domain.sensor.dto.SensorPayload
import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.global.exception.BusinessException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID

/**
 * SensorService 단위 테스트.
 * 센서 데이터 저장 및 조회 로직을 검증합니다.
 */
@ExtendWith(MockitoExtension::class)
class SensorServiceTest {

    @Mock private lateinit var sensorDataRepository: SensorDataRepository
    @Mock private lateinit var deviceRepository: DeviceRepository

    private lateinit var sensorService: SensorService

    private val userId = UUID.randomUUID()
    private val deviceId = UUID.randomUUID()

    @BeforeEach
    fun setUp() {
        sensorService = SensorService(sensorDataRepository, deviceRepository)
    }

    // ── 센서 데이터 저장 ──────────────────────────────────────────────────

    @Test
    fun `saveSensorData returns null when device not found`() {
        // given
        `when`(deviceRepository.findById(deviceId)).thenReturn(Optional.empty())
        val payload = SensorPayload(temperature = BigDecimal("25.5"), humidity = BigDecimal("60.0"))

        // when
        val result = sensorService.saveSensorData(deviceId, payload)

        // then
        assertNull(result)
    }

    @Test
    fun `saveSensorData saves and returns SensorData when device exists`() {
        // given
        val user = User(email = "user@test.com", passwordHash = "hash")
        val device = Device(user = user, name = "기기1", deviceKey = "testkey12345678901234567890abcd")
        val payload = SensorPayload(temperature = BigDecimal("25.5"), humidity = BigDecimal("60.0"), co2 = BigDecimal("400"))
        val sensorData = SensorData(
            time = OffsetDateTime.now(),
            device = device,
            temperature = payload.temperature,
            humidity = payload.humidity,
            co2 = payload.co2,
        )
        `when`(deviceRepository.findById(deviceId)).thenReturn(Optional.of(device))
        `when`(sensorDataRepository.save(org.mockito.ArgumentMatchers.any(SensorData::class.java))).thenReturn(sensorData)

        // when
        val result = sensorService.saveSensorData(deviceId, payload)

        // then
        assertEquals(BigDecimal("25.5"), result?.temperature)
        assertEquals(BigDecimal("60.0"), result?.humidity)
        assertEquals(BigDecimal("400"), result?.co2)
    }

    // ── 센서 데이터 조회 ──────────────────────────────────────────────────

    @Test
    fun `findByDeviceAndTimeRange throws BusinessException when device not found`() {
        // given
        `when`(deviceRepository.findById(deviceId)).thenReturn(Optional.empty())
        val now = OffsetDateTime.now()

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            sensorService.findByDeviceAndTimeRange(deviceId, userId, now.minusHours(1), now)
        }
        assertEquals("DEVICE_NOT_FOUND", ex.errorCode)
    }

    @Test
    fun `findByDeviceAndTimeRange throws BusinessException when device belongs to different user`() {
        // given
        val anotherUserId = UUID.randomUUID()
        val user = User(email = "other@test.com", passwordHash = "hash")
        val device = Device(user = user, name = "기기1", deviceKey = "testkey12345678901234567890abcd")
        `when`(deviceRepository.findById(deviceId)).thenReturn(Optional.of(device))
        val now = OffsetDateTime.now()

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            sensorService.findByDeviceAndTimeRange(deviceId, anotherUserId, now.minusHours(1), now)
        }
        assertEquals("DEVICE_NOT_FOUND", ex.errorCode)
    }
}
