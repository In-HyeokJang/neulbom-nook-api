package com.neulbom.nook.api.domain.sensor

import com.neulbom.nook.api.domain.device.Device
import com.neulbom.nook.api.domain.device.DeviceRepository
import com.neulbom.nook.api.domain.sensor.dto.SensorPayload
import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.global.exception.BusinessException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.data.domain.Pageable
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID

/**
 * SensorService 단위 테스트.
 * 센서 데이터 저장, 조회, 차트 이력 분기 로직을 검증합니다.
 */
@ExtendWith(MockitoExtension::class)
class SensorServiceTest {

    @Mock private lateinit var sensorDataRepository: SensorDataRepository
    @Mock private lateinit var sensorHourlyRepository: SensorHourlyRepository
    @Mock private lateinit var deviceRepository: DeviceRepository

    private lateinit var sensorService: SensorService

    private val userId = UUID.randomUUID()
    private val deviceId = UUID.randomUUID()

    @BeforeEach
    fun setUp() {
        sensorService = SensorService(sensorDataRepository, sensorHourlyRepository, deviceRepository)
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
        val user = User(email = "user@test.com", passwordHash = "hash", nickname = "tester")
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

    // ── 센서 데이터 범위 조회 ────────────────────────────────────────────

    @Test
    fun `findByDeviceAndTimeRange throws BusinessException when device not found`() {
        // given — findByIdAndUserId returns null (기기 없음)
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(null)
        val now = OffsetDateTime.now()

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            sensorService.findByDeviceAndTimeRange(deviceId, userId, now.minusHours(1), now)
        }
        assertEquals("DEVICE_NOT_FOUND", ex.errorCode)
    }

    @Test
    fun `findByDeviceAndTimeRange throws BusinessException when device belongs to different user`() {
        // given — findByIdAndUserId(deviceId, anotherUserId) returns null (다른 사용자 소유 또는 없음)
        val anotherUserId = UUID.randomUUID()
        `when`(deviceRepository.findByIdAndUserId(deviceId, anotherUserId)).thenReturn(null)
        val now = OffsetDateTime.now()

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            sensorService.findByDeviceAndTimeRange(deviceId, anotherUserId, now.minusHours(1), now)
        }
        assertEquals("DEVICE_NOT_FOUND", ex.errorCode)
    }

    // ── 차트 이력 조회 (getHistory) ──────────────────────────────────────

    @Test
    fun `getHistory throws BusinessException when device not found`() {
        // given
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(null)
        val now = OffsetDateTime.now()

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            sensorService.getHistory(deviceId, userId, now.minusHours(6), now)
        }
        assertEquals("DEVICE_NOT_FOUND", ex.errorCode)
    }

    @Test
    fun `getHistory returns raw resolution when range is within 24 hours`() {
        // given
        val user = User(email = "user@test.com", passwordHash = "hash", nickname = "tester")
        val device = Device(user = user, name = "기기1", deviceKey = "testkey12345678901234567890abcd")
        val now = OffsetDateTime.now()
        val from = now.minusHours(6)
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(device)
        `when`(sensorDataRepository.findAllByDeviceIdAndTimeBetweenOrderByTimeDesc(eq(deviceId), eq(from), eq(now), any(Pageable::class.java)))
            .thenReturn(emptyList())

        // when
        val result = sensorService.getHistory(deviceId, userId, from, now)

        // then
        assertEquals("raw", result.resolution)
    }

    @Test
    fun `getHistory returns hourly resolution when range exceeds 24 hours`() {
        // given
        val user = User(email = "user@test.com", passwordHash = "hash", nickname = "tester")
        val device = Device(user = user, name = "기기1", deviceKey = "testkey12345678901234567890abcd")
        val now = OffsetDateTime.now()
        val from = now.minusDays(7)
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(device)
        `when`(sensorHourlyRepository.findAllByDeviceIdAndBucketBetweenOrderByBucketDesc(eq(deviceId), eq(from), eq(now), any(Pageable::class.java)))
            .thenReturn(emptyList())

        // when
        val result = sensorService.getHistory(deviceId, userId, from, now)

        // then
        assertEquals("hourly", result.resolution)
    }

    // ── 조회 범위 상한 (API-13) ────────────────────────────────────────────

    private fun ownedDevice(): Device {
        val user = User(email = "user@test.com", passwordHash = "hash", nickname = "tester")
        val device = Device(user = user, name = "기기1", deviceKey = "testkey12345678901234567890abcd")
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(device)
        return device
    }

    @Test
    fun `raw 조회는 24시간을 넘는 구간을 거부한다`() {
        // 잘못 적은 날짜 하나로 수백만 행이 메모리에 올라오던 자리다
        ownedDevice()
        val now = OffsetDateTime.now()

        val ex = assertThrows(BusinessException::class.java) {
            sensorService.findByDeviceAndTimeRange(deviceId, userId, now.minusDays(3), now)
        }

        assertEquals("TIME_RANGE_TOO_WIDE", ex.errorCode)
        // 막기만 하면 사용자는 다음에 뭘 해야 할지 모른다 — 대안을 문구에 담는다
        assertTrue(ex.message.contains("/sensor/history"))
    }

    @Test
    fun `이력 조회는 366일을 넘는 구간을 거부한다`() {
        ownedDevice()
        val now = OffsetDateTime.now()

        val ex = assertThrows(BusinessException::class.java) {
            sensorService.getHistory(deviceId, userId, now.minusDays(400), now)
        }

        assertEquals("TIME_RANGE_TOO_WIDE", ex.errorCode)
    }

    @Test
    fun `시작이 종료보다 뒤면 400`() {
        ownedDevice()
        val now = OffsetDateTime.now()

        val ex = assertThrows(BusinessException::class.java) {
            sensorService.getHistory(deviceId, userId, now, now.minusHours(1))
        }

        assertEquals("INVALID_TIME_RANGE", ex.errorCode)
    }

    @Test
    fun `범위 검사보다 소유권 검사가 먼저다`() {
        // 남의 기기 id 로 이상한 구간을 물으면 400 이 아니라 404 여야 한다.
        // 400 을 주면 "그 기기는 있다"는 사실이 새어 나간다.
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(null)
        val now = OffsetDateTime.now()

        val ex = assertThrows(BusinessException::class.java) {
            sensorService.findByDeviceAndTimeRange(deviceId, userId, now.minusDays(999), now)
        }

        assertEquals("DEVICE_NOT_FOUND", ex.errorCode)
    }
}
