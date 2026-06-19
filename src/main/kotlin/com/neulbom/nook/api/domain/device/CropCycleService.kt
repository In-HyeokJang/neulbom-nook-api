package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.CropCycleResponse
import com.neulbom.nook.api.domain.device.dto.CropCycleStartRequest
import com.neulbom.nook.api.global.exception.BusinessException
import com.neulbom.nook.api.global.scheduler.DynamicSchedulerService
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 작물 재배 사이클 관리 서비스.
 * 기기별 재배 이력(crop_cycles) CRUD 및 급수 스케줄러 연동을 담당합니다.
 */
@Service
@Transactional(readOnly = true)
class CropCycleService(
    private val cropCycleRepository: CropCycleRepository,
    private val deviceRepository: DeviceRepository,
    private val dynamicSchedulerService: DynamicSchedulerService,
) {

    /**
     * 새 작물 재배를 시작합니다.
     * 현재 재배 중인 작물(harvestedAt IS NULL)이 있으면 자동으로 수확 처리 후 새 사이클을 생성합니다.
     * isActive=true인 경우 급수 스케줄러도 자동으로 등록됩니다.
     *
     * @param deviceId 기기 UUID
     * @param userId   요청 사용자 ID (소유권 검증)
     * @param request  작물 종류 및 급수 설정
     * @return 생성된 재배 사이클 응답
     * @throws BusinessException 기기를 찾을 수 없거나 권한이 없는 경우
     */
    @Transactional
    fun startNewCycle(deviceId: UUID, userId: UUID, request: CropCycleStartRequest): CropCycleResponse {
        val device = verifyOwnership(deviceId, userId)

        // 현재 재배 중인 작물 자동 수확 처리
        cropCycleRepository.findCurrentByDeviceId(deviceId)?.apply {
            harvestedAt = OffsetDateTime.now()
            isActive = false
        }

        val cycle = cropCycleRepository.save(
            CropCycle(
                device = device,
                cropType = request.cropType,
                waterIntervalMin = request.waterIntervalMin,
                waterDurationSec = request.waterDurationSec,
                isActive = request.isActive,
                notes = request.notes,
            ),
        )

        if (request.isActive) {
            dynamicSchedulerService.register(deviceId, request.waterIntervalMin, request.waterDurationSec)
        } else {
            dynamicSchedulerService.cancel(deviceId)
        }

        return CropCycleResponse.from(cycle)
    }

    /**
     * 현재 재배 중인 작물을 수확 처리합니다.
     * harvestedAt을 현재 시각으로 설정하고, 급수 스케줄러를 취소합니다.
     *
     * @param deviceId 기기 UUID
     * @param userId   요청 사용자 ID (소유권 검증)
     * @return 수확 처리된 재배 사이클 응답
     * @throws BusinessException 기기 없음, 권한 없음, 또는 재배 중인 작물이 없는 경우
     */
    @Transactional
    fun harvestCurrent(deviceId: UUID, userId: UUID): CropCycleResponse {
        verifyOwnership(deviceId, userId)

        val cycle = cropCycleRepository.findCurrentByDeviceId(deviceId)
            ?: throw BusinessException("CROP_CYCLE_NOT_FOUND", "현재 재배 중인 작물이 없습니다.", HttpStatus.NOT_FOUND)

        cycle.harvestedAt = OffsetDateTime.now()
        cycle.isActive = false

        dynamicSchedulerService.cancel(deviceId)

        return CropCycleResponse.from(cycle)
    }

    /**
     * 기기의 작물 재배 이력을 최신순으로 조회합니다.
     *
     * @param deviceId 기기 UUID
     * @param userId   요청 사용자 ID (소유권 검증)
     * @return 재배 사이클 이력 목록 (재배 시작 일시 내림차순)
     * @throws BusinessException 기기를 찾을 수 없거나 권한이 없는 경우
     */
    fun findHistory(deviceId: UUID, userId: UUID): List<CropCycleResponse> {
        verifyOwnership(deviceId, userId)
        return cropCycleRepository.findAllByDeviceIdOrderByStartedAtDesc(deviceId)
            .map { CropCycleResponse.from(it) }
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
