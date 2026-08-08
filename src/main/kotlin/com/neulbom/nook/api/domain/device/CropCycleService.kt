package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.CropCycleResponse
import com.neulbom.nook.api.domain.device.dto.CropCycleStartRequest
import com.neulbom.nook.api.global.exception.BusinessException
import com.neulbom.nook.api.global.scheduler.DynamicSchedulerService
import com.neulbom.nook.api.global.transaction.AfterCommit
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 작물 재배 사이클 관리 서비스.
 * 기기별 재배 이력(crop_cycles) CRUD 및 급수 스케줄러 연동을 담당합니다.
 *
 * ★ 스케줄의 진실은 언제나 [DeviceSetting] 하나입니다.
 *   이 서비스는 스케줄러를 직접 등록하지 않고, 먼저 DeviceSetting 을 갱신한 뒤 그것으로
 *   등록합니다. 예전에는 crop_cycles 의 값으로 스케줄러를 바로 등록했는데, 앱 재시작 시
 *   [DeviceSettingService.restoreSchedulers] 가 DeviceSetting 만 읽기 때문에 그 스케줄은
 *   조용히 사라졌습니다. 화면의 토글 상태와 실제로 도는 스케줄이 갈라지는 원인이었습니다.
 */
@Service
@Transactional(readOnly = true)
class CropCycleService(
    private val cropCycleRepository: CropCycleRepository,
    private val deviceRepository: DeviceRepository,
    private val deviceSettingRepository: DeviceSettingRepository,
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

        // 작물의 급수 조건을 DeviceSetting 에 반영하고, 그 DeviceSetting 으로 스케줄을 등록한다.
        // (등록 경로가 하나여야 앱 재시작 후에도 같은 스케줄이 복원된다)
        val setting = deviceSettingRepository.findByDeviceId(deviceId)?.apply {
            cropType = request.cropType
            waterIntervalMin = request.waterIntervalMin
            waterDurationSec = request.waterDurationSec
            isActive = request.isActive
        } ?: deviceSettingRepository.save(
            DeviceSetting(
                device = device,
                cropType = request.cropType,
                waterIntervalMin = request.waterIntervalMin,
                waterDurationSec = request.waterDurationSec,
                isActive = request.isActive,
            ),
        )
        // 커밋 후에 건다 — 롤백되면 저장 안 된 작물 설정으로 물이 나가게 된다.
        AfterCommit.execute { dynamicSchedulerService.register(deviceId, setting) } // isActive=false면 내부에서 cancel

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

        // DeviceSetting 도 함께 끈다. 여기서 안 끄면 앱 재시작 시 restoreSchedulers 가
        // isActive=true 인 옛 설정을 보고 수확한 작물의 스케줄을 되살린다.
        deviceSettingRepository.findByDeviceId(deviceId)?.isActive = false
        // 취소도 커밋 후다. 먼저 취소해 두면 롤백된 뒤에도 취소는 그대로 남아,
        // 수확되지 않은 작물에 서버 재시작 전까지 물이 나가지 않는다.
        AfterCommit.execute { dynamicSchedulerService.cancel(deviceId) }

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
