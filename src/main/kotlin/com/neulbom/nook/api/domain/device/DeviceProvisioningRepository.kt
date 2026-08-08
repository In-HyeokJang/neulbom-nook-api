package com.neulbom.nook.api.domain.device

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

/**
 * 기기 프로비저닝 레코드 저장소.
 */
interface DeviceProvisioningRepository : JpaRepository<DeviceProvisioning, UUID> {

    /** 정규화된 claim_code로 프로비저닝 레코드를 조회합니다. */
    fun findByClaimCode(claimCode: String): DeviceProvisioning?

    /**
     * [findByClaimCode]와 같지만 그 행에 쓰기 잠금을 겁니다 (`SELECT ... FOR UPDATE`).
     *
     * claim 은 "읽고 → 사용됐는지 보고 → 주인을 붙이고 → 사용됨으로 표시"라, 잠그지 않으면
     * 같은 코드로 동시에 들어온 두 요청이 **둘 다** 미사용으로 읽는다. 둘 다 성공 응답을
     * 받지만 기기 주인은 나중에 커밋한 쪽 하나뿐이다. 먼저 등록한 사람은 "등록됐습니다"를
     * 보고 나서 기기 목록에 아무것도 없는 상황을 겪는다.
     *
     * 코드 입력은 사람이 하는 일이라 흔한 상황은 아니다. 다만 등록이 안 되는 것 같아
     * 버튼을 두 번 누르는 것만으로 재현되고, 그 결과가 "말없이 남의 것이 됨"이라 무겁다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM DeviceProvisioning p WHERE p.claimCode = :claimCode")
    fun findByClaimCodeForUpdate(@Param("claimCode") claimCode: String): DeviceProvisioning?

    /**
     * [JpaRepository.findById]와 같지만 쓰기 잠금을 겁니다.
     *
     * 재발급은 device_key 를 바꾼다. claim 이 잠근 행을 재발급이 건드리려 하면 기다리게 해서,
     * claim 이 방금 읽은 key 가 그 사이에 바뀌는 일을 막는다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM DeviceProvisioning p WHERE p.id = :id")
    fun findByIdForUpdate(@Param("id") id: UUID): DeviceProvisioning?

    /** 동일 device_key 존재 여부 (생성 시 고유성 보장용). */
    fun existsByDeviceKey(deviceKey: String): Boolean

    /** 동일 claim_code 존재 여부 (생성 시 고유성 보장용). */
    fun existsByClaimCode(claimCode: String): Boolean

    /** 관리자 대시보드 통계용 클레임 완료 건수. */
    fun countByClaimedAtIsNotNull(): Long

    /**
     * 관리자 목록용 조인 조회. provisioning ⇄ devices(device_key) ⇄ users.
     * status 필터: null=전체 / UNCLAIMED / WAITING / ONLINE / INACTIVE.
     */
    @Query(
        value = """
            SELECT p.id AS provisioningId, d.id AS deviceId, p.claim_code AS claimCode,
                   p.device_key AS deviceKey, p.batch_label AS batchLabel, p.claimed_at AS claimedAt,
                   p.created_at AS createdAt, d.is_active AS deviceActive, d.status AS deviceStatus,
                   d.last_seen_at AS lastSeenAt, u.email AS ownerEmail, u.nickname AS ownerNickname
            FROM device_provisioning p
            -- device_key는 provisioning 테이블 전체에서 유일함(생성 시 generateUniqueDeviceKey가 보장) —
            -- 이 조인은 provisioning 1건당 device를 최대 1건만 매칭한다(행 부풀림 없음).
            LEFT JOIN devices d ON d.device_key = p.device_key
            LEFT JOIN users u ON u.id = d.user_id
            WHERE (:q IS NULL OR p.claim_code ILIKE ('%' || :q || '%')
                   OR u.email ILIKE ('%' || :q || '%') OR u.nickname ILIKE ('%' || :q || '%'))
              AND (:status IS NULL
                   OR (:status = 'UNCLAIMED' AND p.claimed_at IS NULL)
                   OR (:status = 'INACTIVE'  AND p.claimed_at IS NOT NULL AND d.is_active = false)
                   OR (:status = 'ONLINE'    AND p.claimed_at IS NOT NULL AND d.is_active = true AND d.status = 'ONLINE')
                   OR (:status = 'WAITING'   AND p.claimed_at IS NOT NULL AND (d.is_active IS NULL OR d.is_active = true) AND (d.status IS NULL OR d.status <> 'ONLINE')))
            ORDER BY p.created_at DESC
        """,
        countQuery = """
            SELECT COUNT(*) FROM device_provisioning p
            LEFT JOIN devices d ON d.device_key = p.device_key
            LEFT JOIN users u ON u.id = d.user_id
            WHERE (:q IS NULL OR p.claim_code ILIKE ('%' || :q || '%')
                   OR u.email ILIKE ('%' || :q || '%') OR u.nickname ILIKE ('%' || :q || '%'))
              AND (:status IS NULL
                   OR (:status = 'UNCLAIMED' AND p.claimed_at IS NULL)
                   OR (:status = 'INACTIVE'  AND p.claimed_at IS NOT NULL AND d.is_active = false)
                   OR (:status = 'ONLINE'    AND p.claimed_at IS NOT NULL AND d.is_active = true AND d.status = 'ONLINE')
                   OR (:status = 'WAITING'   AND p.claimed_at IS NOT NULL AND (d.is_active IS NULL OR d.is_active = true) AND (d.status IS NULL OR d.status <> 'ONLINE')))
        """,
        nativeQuery = true,
    )
    fun searchForAdmin(
        @Param("q") q: String?,
        @Param("status") status: String?,
        pageable: Pageable,
    ): Page<ProvisioningRow>
}

/** 관리자 목록 조인 조회 결과 projection. */
interface ProvisioningRow {
    val provisioningId: UUID
    val deviceId: UUID?
    val claimCode: String
    val deviceKey: String
    val batchLabel: String?
    // native 쿼리 projection은 raw JDBC 타입을 받는다 — timestamptz는 Instant로 온다.
    // (엔티티는 Hibernate가 OffsetDateTime으로 매핑하지만 native projection엔 컨버터가 없다.)
    // 서비스(ProvisioningQueryService)에서 OffsetDateTime으로 변환한다.
    val claimedAt: Instant?
    val createdAt: Instant
    val deviceActive: Boolean?
    val deviceStatus: String?
    val lastSeenAt: Instant?
    val ownerEmail: String?
    val ownerNickname: String?
}
