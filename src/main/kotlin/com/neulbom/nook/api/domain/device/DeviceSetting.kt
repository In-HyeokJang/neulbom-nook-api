package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.global.entity.BaseEntity
import jakarta.persistence.*
import java.util.UUID

/**
 * 기기별 급수 스케줄 및 작물 환경 설정 엔티티.
 *
 * @property device            소유 기기 (1:1 관계)
 * @property cropType          작물 종류 (예: 상추, 바질)
 * @property waterIntervalMin  급수 간격 (분 단위)
 * @property waterDurationSec  급수 지속 시간 (초 단위)
 * @property isActive          급수 스케줄러 활성화 여부
 */
@Entity
@Table(name = "device_settings")
class DeviceSetting(

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "device_id", nullable = false, unique = true)
    val device: Device,

    @Column(name = "crop_type", nullable = false)
    var cropType: String,

    @Column(name = "water_interval_min", nullable = false)
    var waterIntervalMin: Int,

    @Column(name = "water_duration_sec", nullable = false)
    var waterDurationSec: Int,

    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,
) : BaseEntity() {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null
}
