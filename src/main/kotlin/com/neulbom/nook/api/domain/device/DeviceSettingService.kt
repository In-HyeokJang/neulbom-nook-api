package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.DeviceSettingRequest
import com.neulbom.nook.api.domain.device.dto.DeviceSettingResponse
import com.neulbom.nook.api.global.exception.BusinessException
import com.neulbom.nook.api.global.scheduler.DynamicSchedulerService
import com.neulbom.nook.api.global.transaction.AfterCommit
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * 기기 설정(급수 스케줄) CRUD 및 동적 스케줄러 연동 서비스.
 *
 * 설정 저장/수정 시 DynamicSchedulerService와 연동하여 급수 스케줄을 자동으로 등록/변경/취소합니다.
 * 앱 시작 시 DB의 활성화된 설정을 로드하여 스케줄을 복원합니다.
 */
@Service
@Transactional(readOnly = true)
class DeviceSettingService(
    private val deviceSettingRepository: DeviceSettingRepository,
    private val deviceRepository: DeviceRepository,
    private val dynamicSchedulerService: DynamicSchedulerService,
) {

    // [FIX] 인라인 LoggerFactory.getLogger(javaClass) → 클래스 레벨 필드로 이동
    private val log = LoggerFactory.getLogger(javaClass)

    /**
     * 앱 시작 시 활성화된 모든 기기 설정을 로드하여 스케줄을 복원합니다.
     * 서버 재시작 후에도 급수 스케줄이 유지됩니다.
     */
    @EventListener(ApplicationReadyEvent::class)
    fun restoreSchedulers() {
        val activeSettings = deviceSettingRepository.findAllByIsActiveTrueWithDevice()
        activeSettings.forEach { setting ->
            dynamicSchedulerService.register(setting.device.id!!, setting)
        }
        if (activeSettings.isNotEmpty()) {
            log.info("급수 스케줄 복원 완료. 활성 기기 수={}", activeSettings.size)
        }
    }

    /**
     * 특정 기기의 설정을 조회합니다.
     *
     * @param deviceId 기기 UUID
     * @param userId   요청 사용자 ID (소유권 검증)
     * @return DeviceSettingResponse
     * @throws BusinessException 기기를 찾을 수 없거나 설정이 없는 경우
     */
    fun findByDeviceId(deviceId: UUID, userId: UUID): DeviceSettingResponse {
        verifyOwnership(deviceId, userId)
        val setting = deviceSettingRepository.findByDeviceId(deviceId)
            ?: throw BusinessException("SETTING_NOT_FOUND", "기기 설정을 찾을 수 없습니다.", HttpStatus.NOT_FOUND)
        return DeviceSettingResponse.from(setting)
    }

    /**
     * 기기 설정을 저장하거나 수정합니다.
     * 기존 설정이 없으면 새로 생성하고, 있으면 수정합니다.
     * 저장 후 DynamicSchedulerService를 통해 급수 스케줄을 자동으로 등록/변경합니다.
     *
     * @param deviceId 기기 UUID
     * @param userId   요청 사용자 ID (소유권 검증)
     * @param request  설정 요청 DTO
     * @return 저장된 DeviceSettingResponse
     * @throws BusinessException 기기를 찾을 수 없는 경우
     */
    @Transactional
    fun upsert(deviceId: UUID, userId: UUID, request: DeviceSettingRequest): DeviceSettingResponse {
        val device = verifyOwnership(deviceId, userId)

        val setting = deviceSettingRepository.findByDeviceId(deviceId)?.apply {
            // 기존 설정 수정
            cropType = request.cropType
            waterIntervalMin = request.waterIntervalMin
            waterDurationSec = request.waterDurationSec
            isActive = request.isActive
            temperatureMax = request.temperatureMax
            temperatureMin = request.temperatureMin
            soilMoistureMin = request.soilMoistureMin
            humidityMin = request.humidityMin
        } ?: deviceSettingRepository.save(
            DeviceSetting(
                device = device,
                cropType = request.cropType,
                waterIntervalMin = request.waterIntervalMin,
                waterDurationSec = request.waterDurationSec,
                isActive = request.isActive,
                temperatureMax = request.temperatureMax,
                temperatureMin = request.temperatureMin,
                soilMoistureMin = request.soilMoistureMin,
                humidityMin = request.humidityMin,
            ),
        )

        // 스케줄러 등록/변경 (isActive=false면 취소).
        // 커밋 후로 미룬다 — 여기서 바로 걸면 뒤에서 롤백됐을 때 저장되지 않은 설정으로
        // 물이 나간다. 화면에는 옛 설정이, 기기에는 새 주기가 걸린 상태가 된다.
        AfterCommit.execute { dynamicSchedulerService.register(deviceId, setting) }
        return DeviceSettingResponse.from(setting)
    }

    /**
     * 기기 소유권을 검증합니다.
     *
     * @param deviceId 기기 UUID
     * @param userId   요청 사용자 ID
     * @return 검증된 Device 엔티티
     * @throws BusinessException 기기를 찾을 수 없거나 권한이 없는 경우
     */
    private fun verifyOwnership(deviceId: UUID, userId: UUID): Device =
        deviceRepository.findByIdAndUserId(deviceId, userId)
            ?: throw BusinessException("DEVICE_NOT_FOUND", "기기를 찾을 수 없습니다.", HttpStatus.NOT_FOUND)
}
