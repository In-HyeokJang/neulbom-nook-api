package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.CropCycleStartRequest
import com.neulbom.nook.api.global.exception.BusinessException
import com.neulbom.nook.api.global.scheduler.DynamicSchedulerService
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.eq
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.*
import org.mockito.junit.jupiter.MockitoExtension
import java.util.UUID

/**
 * CropCycleService 단위 테스트.
 * 새 작물 시작(자동 수확 포함), 수확, 이력 조회 로직을 검증합니다.
 */
@ExtendWith(MockitoExtension::class)
class CropCycleServiceTest {

    @Mock private lateinit var cropCycleRepository: CropCycleRepository
    @Mock private lateinit var deviceRepository: DeviceRepository
    @Mock private lateinit var deviceSettingRepository: DeviceSettingRepository
    @Mock private lateinit var dynamicSchedulerService: DynamicSchedulerService

    @InjectMocks private lateinit var cropCycleService: CropCycleService

    private val userId = UUID.randomUUID()
    private val deviceId = UUID.randomUUID()
    private lateinit var mockDevice: Device

    @BeforeEach
    fun setUp() {
        mockDevice = mock(Device::class.java)
        lenient().`when`(mockDevice.id).thenReturn(deviceId)
    }

    // ── 새 작물 재배 시작 ────────────────────────────────────────────

    @Test
    fun `startNewCycle creates new cycle when no current cycle`() {
        // given
        val request = CropCycleStartRequest(cropType = "상추", waterIntervalMin = 60, waterDurationSec = 5)
        val savedCycle = createCycle(mockDevice, "상추", 60, 5)
        val existingSetting = createSetting(mockDevice, "이전작물", 120, 10, isActive = false)
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(mockDevice)
        `when`(cropCycleRepository.findCurrentByDeviceId(deviceId)).thenReturn(null)
        `when`(cropCycleRepository.save(any(CropCycle::class.java))).thenReturn(savedCycle)
        `when`(deviceSettingRepository.findByDeviceId(deviceId)).thenReturn(existingSetting)

        // when
        val result = cropCycleService.startNewCycle(deviceId, userId, request)

        // then
        assertEquals("상추", result.cropType)
        assertTrue(result.isCurrentlyCultivating)
        // 스케줄은 반드시 DeviceSetting 을 거쳐 등록된다 — 그래야 앱 재시작 시 복원된다
        assertEquals("상추", existingSetting.cropType)
        assertEquals(60, existingSetting.waterIntervalMin)
        assertEquals(5, existingSetting.waterDurationSec)
        verify(dynamicSchedulerService).register(deviceId, existingSetting)
    }

    @Test
    fun `startNewCycle creates DeviceSetting when device has none`() {
        // given — 설정이 아직 없는 기기
        val request = CropCycleStartRequest(cropType = "바질", waterIntervalMin = 180, waterDurationSec = 7)
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(mockDevice)
        `when`(cropCycleRepository.findCurrentByDeviceId(deviceId)).thenReturn(null)
        `when`(cropCycleRepository.save(any(CropCycle::class.java))).thenReturn(createCycle(mockDevice, "바질", 180, 7))
        `when`(deviceSettingRepository.findByDeviceId(deviceId)).thenReturn(null)
        `when`(deviceSettingRepository.save(any(DeviceSetting::class.java)))
            .thenAnswer { it.getArgument<DeviceSetting>(0) }

        // when
        cropCycleService.startNewCycle(deviceId, userId, request)

        // then — 새 DeviceSetting 이 만들어지고 그것으로 등록된다
        verify(deviceSettingRepository).save(any(DeviceSetting::class.java))
        verify(dynamicSchedulerService).register(eq(deviceId), any(DeviceSetting::class.java))
    }

    @Test
    fun `startNewCycle with isActive false cancels schedule via setting`() {
        // given — 시간표 급수를 끈 채 작물만 등록하는 경우
        val request = CropCycleStartRequest(
            cropType = "상추", waterIntervalMin = 60, waterDurationSec = 5, isActive = false,
        )
        val setting = createSetting(mockDevice, "상추", 60, 5, isActive = true)
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(mockDevice)
        `when`(cropCycleRepository.findCurrentByDeviceId(deviceId)).thenReturn(null)
        `when`(cropCycleRepository.save(any(CropCycle::class.java))).thenReturn(createCycle(mockDevice, "상추", 60, 5))
        `when`(deviceSettingRepository.findByDeviceId(deviceId)).thenReturn(setting)

        // when
        cropCycleService.startNewCycle(deviceId, userId, request)

        // then — 작물 등록이 사용자가 꺼둔 토글을 되켜지 않는다
        assertFalse(setting.isActive)
        verify(dynamicSchedulerService).register(deviceId, setting)
    }

    @Test
    fun `startNewCycle auto-harvests existing cycle before creating new one`() {
        // given — 기존 재배 중인 작물 있음
        val request = CropCycleStartRequest(cropType = "토마토", waterIntervalMin = 120, waterDurationSec = 10)
        val existingCycle = createCycle(mockDevice, "상추", 60, 5)
        val newCycle = createCycle(mockDevice, "토마토", 120, 10)
        val setting = createSetting(mockDevice, "상추", 60, 5, isActive = true)
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(mockDevice)
        `when`(cropCycleRepository.findCurrentByDeviceId(deviceId)).thenReturn(existingCycle)
        `when`(cropCycleRepository.save(any(CropCycle::class.java))).thenReturn(newCycle)
        `when`(deviceSettingRepository.findByDeviceId(deviceId)).thenReturn(setting)

        // when
        cropCycleService.startNewCycle(deviceId, userId, request)

        // then — 기존 작물 수확 처리 확인
        assertNotNull(existingCycle.harvestedAt)
        assertFalse(existingCycle.isActive)
        assertEquals(120, setting.waterIntervalMin)
        assertEquals(10, setting.waterDurationSec)
        verify(dynamicSchedulerService).register(deviceId, setting)
    }

    @Test
    fun `startNewCycle throws DEVICE_NOT_FOUND when device not owned`() {
        // given — deviceRepository returns null
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(null)

        // when & then
        val ex = assertThrows<BusinessException> {
            cropCycleService.startNewCycle(deviceId, userId, CropCycleStartRequest("상추", 60, 5))
        }
        assertEquals("DEVICE_NOT_FOUND", ex.errorCode)
    }

    // ── 현재 작물 수확 ─────────────────────────────────────────────

    @Test
    fun `harvestCurrent sets harvestedAt and cancels scheduler`() {
        // given
        val cycle = createCycle(mockDevice, "상추", 60, 5)
        val setting = createSetting(mockDevice, "상추", 60, 5, isActive = true)
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(mockDevice)
        `when`(cropCycleRepository.findCurrentByDeviceId(deviceId)).thenReturn(cycle)
        `when`(deviceSettingRepository.findByDeviceId(deviceId)).thenReturn(setting)

        // when
        val result = cropCycleService.harvestCurrent(deviceId, userId)

        // then
        assertNotNull(result.harvestedAt)
        assertFalse(result.isActive)
        assertFalse(result.isCurrentlyCultivating)
        // DeviceSetting 도 함께 꺼져야 앱 재시작 시 스케줄이 되살아나지 않는다
        assertFalse(setting.isActive)
        verify(dynamicSchedulerService).cancel(deviceId)
    }

    @Test
    fun `harvestCurrent throws CROP_CYCLE_NOT_FOUND when no active cycle`() {
        // given — 재배 중인 작물 없음
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(mockDevice)
        `when`(cropCycleRepository.findCurrentByDeviceId(deviceId)).thenReturn(null)

        // when & then
        val ex = assertThrows<BusinessException> {
            cropCycleService.harvestCurrent(deviceId, userId)
        }
        assertEquals("CROP_CYCLE_NOT_FOUND", ex.errorCode)
    }

    // ── 재배 이력 조회 ─────────────────────────────────────────────

    @Test
    fun `findHistory returns cycles ordered by startedAt desc`() {
        // given
        `when`(deviceRepository.findByIdAndUserId(deviceId, userId)).thenReturn(mockDevice)
        `when`(cropCycleRepository.findAllByDeviceIdOrderByStartedAtDesc(deviceId)).thenReturn(emptyList())

        // when
        val result = cropCycleService.findHistory(deviceId, userId)

        // then
        assertTrue(result.isEmpty())
        verify(cropCycleRepository).findAllByDeviceIdOrderByStartedAtDesc(deviceId)
    }

    // ── 헬퍼 ──────────────────────────────────────────────────────

    private fun createSetting(
        device: Device,
        cropType: String,
        intervalMin: Int = 60,
        durationSec: Int = 5,
        isActive: Boolean = true,
    ): DeviceSetting = DeviceSetting(
        device = device,
        cropType = cropType,
        waterIntervalMin = intervalMin,
        waterDurationSec = durationSec,
        isActive = isActive,
    )

    private fun createCycle(device: Device, cropType: String, intervalMin: Int = 60, durationSec: Int = 5): CropCycle {
        return CropCycle(
            device = device,
            cropType = cropType,
            waterIntervalMin = intervalMin,
            waterDurationSec = durationSec,
        ).also {
            val idField = CropCycle::class.java.getDeclaredField("id")
            idField.isAccessible = true
            idField.set(it, UUID.randomUUID())
        }
    }
}
