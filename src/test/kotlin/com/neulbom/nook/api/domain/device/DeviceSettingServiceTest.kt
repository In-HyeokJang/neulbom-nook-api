package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.DeviceSettingRequest
import com.neulbom.nook.api.global.exception.BusinessException
import com.neulbom.nook.api.global.scheduler.DynamicSchedulerService
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.*
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.junit.jupiter.MockitoExtension
import java.util.UUID

/**
 * DeviceSettingService 단위 테스트.
 */
@ExtendWith(MockitoExtension::class)
class DeviceSettingServiceTest {

    @Mock private lateinit var deviceSettingRepository: DeviceSettingRepository
    @Mock private lateinit var deviceRepository: DeviceRepository
    @Mock private lateinit var dynamicSchedulerService: DynamicSchedulerService

    @InjectMocks private lateinit var deviceSettingService: DeviceSettingService

    private val userId = UUID.randomUUID()
    private val deviceId = UUID.randomUUID()
    private lateinit var mockDevice: Device

    @BeforeEach
    fun setUp() {
        mockDevice = mock(Device::class.java)
        // lenient: 일부 테스트(예외 경로)에서는 id 접근 없이 종료되므로 strict 오류 방지
        lenient().`when`(mockDevice.id).thenReturn(deviceId)
    }

    // ───────────────────── upsert — 신규 생성 ─────────────────────

    @Test
    fun `upsert creates new setting when none exists`() {
        // given
        val request = DeviceSettingRequest(
            cropType = "상추",
            waterIntervalMin = 60,
            waterDurationSec = 5,
            isActive = true,
        )
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(mockDevice)
        `when`(deviceSettingRepository.findByDeviceId(deviceId)).thenReturn(null)

        val savedSetting = DeviceSetting(
            device = mockDevice,
            cropType = "상추",
            waterIntervalMin = 60,
            waterDurationSec = 5,
        ).also {
            val idField = DeviceSetting::class.java.getDeclaredField("id")
            idField.isAccessible = true
            idField.set(it, UUID.randomUUID())
        }
        `when`(deviceSettingRepository.save(any(DeviceSetting::class.java))).thenReturn(savedSetting)

        // when
        val response = deviceSettingService.upsert(deviceId, userId, request)

        // then
        assertEquals("상추", response.cropType)
        assertEquals(60, response.waterIntervalMin)
        assertEquals(5, response.waterDurationSec)
        assertTrue(response.isActive)
        verify(dynamicSchedulerService).register(deviceId, savedSetting)
    }

    // ───────────────────── upsert — 기존 수정 ─────────────────────

    @Test
    fun `upsert updates existing setting`() {
        // given
        val existing = DeviceSetting(
            device = mockDevice,
            cropType = "바질",
            waterIntervalMin = 30,
            waterDurationSec = 3,
        ).also {
            val idField = DeviceSetting::class.java.getDeclaredField("id")
            idField.isAccessible = true
            idField.set(it, UUID.randomUUID())
        }
        val request = DeviceSettingRequest(
            cropType = "토마토",
            waterIntervalMin = 120,
            waterDurationSec = 10,
            isActive = false,
        )
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(mockDevice)
        `when`(deviceSettingRepository.findByDeviceId(deviceId)).thenReturn(existing)

        // when
        val response = deviceSettingService.upsert(deviceId, userId, request)

        // then — 필드가 수정됨
        assertEquals("토마토", response.cropType)
        assertEquals(120, response.waterIntervalMin)
        assertEquals(10, response.waterDurationSec)
        assertFalse(response.isActive)
        // 스케줄러 갱신 호출 확인
        verify(dynamicSchedulerService).register(deviceId, existing)
        // 신규 save는 호출되지 않음
        verify(deviceSettingRepository, never()).save(any())
    }

    // ───────────────────── upsert — 소유권 없음 ─────────────────────

    @Test
    fun `upsert throws DEVICE_NOT_FOUND when device not owned`() {
        // given — findByIdAndUserId mock 기본값이 null이므로 별도 stub 불필요
        // when / then
        val ex = assertThrows<BusinessException> {
            deviceSettingService.upsert(deviceId, userId, DeviceSettingRequest("상추", 60, 5))
        }
        assertEquals("DEVICE_NOT_FOUND", ex.errorCode)
    }

    // ───────────────────── findByDeviceId ─────────────────────

    @Test
    fun `findByDeviceId returns setting for owned device`() {
        // given
        val setting = DeviceSetting(
            device = mockDevice,
            cropType = "상추",
            waterIntervalMin = 60,
            waterDurationSec = 5,
        ).also {
            val idField = DeviceSetting::class.java.getDeclaredField("id")
            idField.isAccessible = true
            idField.set(it, UUID.randomUUID())
        }
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(mockDevice)
        `when`(deviceSettingRepository.findByDeviceId(deviceId)).thenReturn(setting)

        // when
        val response = deviceSettingService.findByDeviceId(deviceId, userId)

        // then
        assertEquals("상추", response.cropType)
    }

    @Test
    fun `findByDeviceId throws SETTING_NOT_FOUND when no setting`() {
        // given — findByDeviceId mock 기본값이 null이므로 별도 stub 불필요
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(mockDevice)

        // when / then
        val ex = assertThrows<BusinessException> {
            deviceSettingService.findByDeviceId(deviceId, userId)
        }
        assertEquals("SETTING_NOT_FOUND", ex.errorCode)
    }

    // ───────────────────── restoreSchedulers ─────────────────────

    @Test
    fun `restoreSchedulers registers active settings on startup`() {
        // given — 활성 설정 2개
        val device2Id = UUID.randomUUID()
        val mockDevice2 = mock(Device::class.java)
        lenient().`when`(mockDevice2.id).thenReturn(device2Id)
        val setting1 = DeviceSetting(
            device = mockDevice,
            cropType = "상추",
            waterIntervalMin = 60,
            waterDurationSec = 5,
            isActive = true,
        )
        val setting2 = DeviceSetting(
            device = mockDevice2,
            cropType = "바질",
            waterIntervalMin = 30,
            waterDurationSec = 3,
            isActive = true,
        )
        `when`(deviceSettingRepository.findAllByIsActiveTrueWithDevice()).thenReturn(listOf(setting1, setting2))

        // when
        deviceSettingService.restoreSchedulers()

        // then — 2개 모두 register 호출
        verify(dynamicSchedulerService).register(deviceId, setting1)
        verify(dynamicSchedulerService).register(device2Id, setting2)
    }

    @Test
    fun `restoreSchedulers does nothing when no active settings`() {
        // given — 활성 설정 없음
        `when`(deviceSettingRepository.findAllByIsActiveTrueWithDevice()).thenReturn(emptyList())

        // when
        deviceSettingService.restoreSchedulers()

        // then — register 한 번도 호출되지 않음
        verifyNoInteractions(dynamicSchedulerService)
    }
}
