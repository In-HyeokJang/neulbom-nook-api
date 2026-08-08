package com.neulbom.nook.api.domain.device

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.OffsetDateTime
import java.util.UUID

interface DeviceRepository : JpaRepository<Device, UUID> {
    /** 특정 사용자의 활성화된 기기 목록을 조회합니다. */
    fun findAllByUserIdAndIsActiveTrue(userId: UUID): List<Device>
    fun findByDeviceKey(deviceKey: String): Device?

    /** 관리자 대시보드 통계용 활성 기기 수. */
    fun countByIsActiveTrue(): Long

    /** 활성 기기 중 동일 device_key 존재 여부 (V12 partial unique index 대응) */
    @Query("SELECT COUNT(d) > 0 FROM Device d WHERE d.deviceKey = :deviceKey AND d.isActive = true")
    fun existsByDeviceKeyAndIsActiveTrue(@Param("deviceKey") deviceKey: String): Boolean

    /**
     * 특정 사용자 소유의 단일 기기를 조회합니다.
     * 소유권이 없는 기기는 null을 반환합니다.
     */
    @Query("SELECT d FROM Device d WHERE d.id = :id AND d.user.id = :userId AND d.isActive = true")
    fun findByIdAndUserId(@Param("id") id: UUID, @Param("userId") userId: UUID): Device?

    /**
     * [findByIdAndUserId]와 같지만 기기 행에 쓰기 잠금을 겁니다.
     *
     * 수동 급수 상한 판정이 "읽고 → 판단하고 → 기록"이라 그대로 두면 동시 요청 두 건이
     * 둘 다 통과합니다(버튼 연타는 실제로 그런 모양의 요청을 만듭니다). 기기 행을 잠가
     * 같은 기기에 대한 판정을 직렬화합니다. 잠그는 대상이 급수 이력이 아니라 기기인 이유는,
     * 첫 급수일 때 잠글 이력 행 자체가 없기 때문입니다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM Device d WHERE d.id = :id AND d.user.id = :userId AND d.isActive = true")
    fun findByIdAndUserIdForUpdate(@Param("id") id: UUID, @Param("userId") userId: UUID): Device?

    /**
     * [threshold] 이후로 소식이 없는 ONLINE 기기를 OFFLINE 으로 내립니다.
     *
     * `lastSeenAt` 이 null 인데 ONLINE 인 기기도 함께 내린다 — 정상 흐름에서는 나올 수 없는
     * 조합이라 데이터가 어긋난 상태이고, 그대로 두면 영원히 ONLINE 으로 남는다.
     *
     * @return 상태가 바뀐 기기 수
     */
    // flush: 아직 안 나간 변경이 있으면 먼저 내보내야 이 UPDATE 가 그 행까지 본다.
    // clear: 벌크 UPDATE 는 영속성 컨텍스트를 우회하므로, 안 비우면 이후 조회가 옛 상태를 준다.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        """
        UPDATE Device d SET d.status = 'OFFLINE'
        WHERE d.isActive = true AND d.status = 'ONLINE'
          AND (d.lastSeenAt IS NULL OR d.lastSeenAt < :threshold)
        """,
    )
    fun markStaleDevicesOffline(@Param("threshold") threshold: OffsetDateTime): Int

    /** 회원 탈퇴 시 해당 사용자의 모든 활성 기기를 비활성화합니다. */
    @Modifying
    @Query("UPDATE Device d SET d.isActive = false WHERE d.user.id = :userId AND d.isActive = true")
    fun deactivateAllByUserId(@Param("userId") userId: UUID)
}

