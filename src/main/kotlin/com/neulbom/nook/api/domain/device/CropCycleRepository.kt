package com.neulbom.nook.api.domain.device

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

/**
 * 작물 재배 사이클 JPA 리포지토리.
 */
interface CropCycleRepository : JpaRepository<CropCycle, UUID> {

    /**
     * 기기의 재배 이력을 재배 시작 일시 내림차순으로 조회합니다.
     *
     * @param deviceId 기기 UUID
     * @return 재배 사이클 목록 (최신순)
     */
    fun findAllByDeviceIdOrderByStartedAtDesc(deviceId: UUID): List<CropCycle>

    /**
     * 현재 재배 중인 사이클을 조회합니다 (harvestedAt IS NULL).
     * partial index(idx_crop_cycles_current)를 활용합니다.
     *
     * @param deviceId 기기 UUID
     * @return 현재 재배 중인 사이클, 없으면 null
     */
    @Query("SELECT c FROM CropCycle c WHERE c.device.id = :deviceId AND c.harvestedAt IS NULL ORDER BY c.startedAt DESC")
    fun findCurrentByDeviceId(@Param("deviceId") deviceId: UUID): CropCycle?
}
