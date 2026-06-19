package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.global.entity.BaseEntity
import jakarta.persistence.*
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 기기별 작물 재배 사이클 엔티티.
 * [harvestedAt]이 null이면 현재 재배 중, not null이면 수확 완료 상태.
 *
 * @property device            소유 기기
 * @property cropType          작물 종류 (예: 상추, 바질)
 * @property startedAt         재배 시작 일시
 * @property harvestedAt       수확 일시 (null = 재배 중)
 * @property waterIntervalMin  급수 간격 (분 단위)
 * @property waterDurationSec  급수 지속 시간 (초 단위)
 * @property isActive          급수 스케줄러 활성화 여부
 * @property notes             재배 메모 (선택)
 */
@Entity
@Table(name = "crop_cycles")
class CropCycle(

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "device_id", nullable = false)
    val device: Device,

    @Column(name = "crop_type", nullable = false)
    var cropType: String,

    @Column(name = "started_at", nullable = false, updatable = false)
    val startedAt: OffsetDateTime = OffsetDateTime.now(),

    @Column(name = "harvested_at")
    var harvestedAt: OffsetDateTime? = null,

    @Column(name = "water_interval_min", nullable = false)
    var waterIntervalMin: Int,

    @Column(name = "water_duration_sec", nullable = false)
    var waterDurationSec: Int,

    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,

    @Column(name = "notes")
    var notes: String? = null,

) : BaseEntity() {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null
}
