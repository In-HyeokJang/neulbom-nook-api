package com.neulbom.nook.api.domain.device.dto

import com.neulbom.nook.api.domain.device.CropCycle
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 작물 재배 사이클 응답 DTO.
 *
 * @property id                     재배 사이클 UUID
 * @property deviceId               기기 UUID
 * @property cropType               작물 종류
 * @property startedAt              재배 시작 일시
 * @property harvestedAt            수확 일시 (null = 재배 중)
 * @property waterIntervalMin       급수 간격 (분)
 * @property waterDurationSec       급수 지속 시간 (초)
 * @property isActive               급수 스케줄러 활성화 여부
 * @property notes                  재배 메모
 * @property isCurrentlyCultivating 현재 재배 중 여부 (harvestedAt == null)
 */
data class CropCycleResponse(
    val id: UUID,
    val deviceId: UUID,
    val cropType: String,
    val startedAt: OffsetDateTime,
    val harvestedAt: OffsetDateTime?,
    val waterIntervalMin: Int,
    val waterDurationSec: Int,
    val isActive: Boolean,
    val notes: String?,
    val isCurrentlyCultivating: Boolean,
) {
    companion object {
        /**
         * CropCycle 엔티티를 응답 DTO로 변환합니다.
         *
         * @param cycle 재배 사이클 엔티티
         * @return CropCycleResponse
         */
        fun from(cycle: CropCycle): CropCycleResponse = CropCycleResponse(
            id = cycle.id!!,
            deviceId = cycle.device.id!!,
            cropType = cycle.cropType,
            startedAt = cycle.startedAt,
            harvestedAt = cycle.harvestedAt,
            waterIntervalMin = cycle.waterIntervalMin,
            waterDurationSec = cycle.waterDurationSec,
            isActive = cycle.isActive,
            notes = cycle.notes,
            isCurrentlyCultivating = cycle.harvestedAt == null,
        )
    }
}
