package com.neulbom.nook.api.domain.device.dto

import java.util.UUID

/**
 * 관리자 기기 사전 생성 응답 DTO.
 *
 * device_key는 펌웨어 플래시/QR 인쇄용, claim_code는 포장 동봉용이다.
 * 이 응답에서만 전체 값이 노출되므로 관리자는 즉시 플래시/인쇄에 사용해야 한다.
 *
 * @property provisioningId 프로비저닝 레코드 id
 * @property deviceId 미claim Device의 id(펌웨어 각인용)
 * @property deviceKey      기기 인증 비밀(펌웨어 각인용)
 * @property claimCode      사용자 대면 코드 (표시용 XXXX-XXXX 포맷)
 */
data class AdminProvisioningResponse(
    val provisioningId: UUID,
    val deviceId: UUID,
    val deviceKey: String,
    val claimCode: String,
)
