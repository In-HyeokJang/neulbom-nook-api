package com.neulbom.nook.api.domain.device

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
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
