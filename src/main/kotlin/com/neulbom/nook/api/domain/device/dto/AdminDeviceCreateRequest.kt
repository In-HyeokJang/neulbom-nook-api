package com.neulbom.nook.api.domain.device.dto

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.Size

/**
 * 관리자 기기 사전 생성(배치) 요청 DTO.
 *
 * @property count      생성할 기기 수 (1~100)
 * @property batchLabel 배치 식별 라벨 (선택, 예: 2026-07-베타100)
 */
data class AdminDeviceCreateRequest(
    @field:Min(value = 1, message = "생성 수는 1개 이상이어야 합니다.")
    @field:Max(value = 100, message = "한 번에 최대 100개까지 생성할 수 있습니다.")
    val count: Int = 1,

    @field:Size(max = 100, message = "배치 라벨은 100자 이하여야 합니다.")
    val batchLabel: String? = null,
)
