package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.global.entity.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 기기 프로비저닝 레코드.
 *
 * 관리자가 사전 발급한 (device_key, claim_code) 쌍을 보관한다. 사용자가 claim_code로
 * 소유 연결(claim)하면 devices 행이 생성되고 이 레코드는 claimed 처리된다.
 *
 * @property deviceKey       기기↔서버 인증 비밀. claim 시 생성되는 Device로 승계된다.
 * @property claimCode       사용자 대면 1회성 페어링 코드(정규화된 대문자 영숫자).
 * @property batchLabel      관리자 배치 생성 라벨(선택).
 * @property claimedAt       claim 완료 일시. null이면 미클레임.
 * @property claimedDeviceId claim 시 생성된 Device의 id.
 */
@Entity
@Table(name = "device_provisioning")
class DeviceProvisioning(
    @Column(name = "device_key", nullable = false, unique = true)
    var deviceKey: String,

    @Column(name = "claim_code", nullable = false, unique = true)
    val claimCode: String,

    @Column(name = "batch_label")
    val batchLabel: String? = null,

    @Column(name = "claimed_at")
    var claimedAt: OffsetDateTime? = null,

    @Column(name = "claimed_device_id")
    var claimedDeviceId: UUID? = null,
) : BaseEntity() {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null

    /** 이미 claim(소유 연결)된 레코드인지 여부. */
    val isClaimed: Boolean
        get() = claimedAt != null
}
