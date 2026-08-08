package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.admin.AdminAuditService
import com.neulbom.nook.api.domain.admin.AuditAction
import com.neulbom.nook.api.domain.device.dto.AdminProvisioningResponse
import com.neulbom.nook.api.domain.device.dto.DeviceResponse
import com.neulbom.nook.api.domain.device.dto.ReissueResponse
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.exception.BusinessException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.SecureRandom
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 기기 프로비저닝(사전 발급) 및 claim(소유 연결)을 담당하는 서비스.
 *
 * - 관리자: (device_key, claim_code) 쌍을 배치로 사전 발급한다.
 * - 사용자: claim_code로 소유 연결(claim)하면, 배치 발급 때 미리 만들어 둔 Device에 주인(user)이 연결되고
 *   이 레코드가 claimed 처리된다.
 *
 * DeviceService를 건드리지 않기 위해 프로비저닝 로직을 분리했다.
 */
@Service
@Transactional(readOnly = true)
class ProvisioningService(
    private val provisioningRepository: DeviceProvisioningRepository,
    private val deviceRepository: DeviceRepository,
    private val userRepository: UserRepository,
    private val adminAuditService: AdminAuditService,
) {

    companion object {
        /** claim 시 이름 미입력 기본값. 사용자는 이후 화면에서 바꾼다. */
        private const val DEFAULT_DEVICE_NAME = "새 화분"

        /** claim code 길이(문자 수). */
        private const val CLAIM_CODE_LENGTH = 8

        /** claim code 알파벳 — 혼동 문자(0/O, 1/I/L) 제외. */
        private const val CLAIM_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    }

    private val secureRandom = SecureRandom()

    /**
     * 관리자가 기기 정체성을 배치로 사전 발급합니다.
     * 각 항목마다 고유한 device_key와 claim_code를 생성해 저장합니다.
     *
     * @param count      생성할 기기 수
     * @param batchLabel 배치 식별 라벨(선택)
     * @return 발급된 (deviceId, device_key, claim_code) 목록 — 이 응답에서만 전체 노출
     */
    @Transactional
    fun createBatch(count: Int, batchLabel: String?): List<AdminProvisioningResponse> =
        (1..count).map {
            val deviceKey = generateUniqueDeviceKey()
            // 제조 시점에 신원(device.id) 확정 — 주인 없는(user=null) Device를 먼저 만든다.
            val device = deviceRepository.save(
                Device(user = null, name = DEFAULT_DEVICE_NAME, deviceKey = deviceKey),
            )
            val saved = provisioningRepository.save(
                DeviceProvisioning(
                    deviceKey = deviceKey,
                    claimCode = generateUniqueClaimCode(),
                    batchLabel = batchLabel,
                ),
            )
            AdminProvisioningResponse(
                provisioningId = saved.id!!,
                deviceId = device.id!!,
                deviceKey = saved.deviceKey,
                claimCode = formatClaimCode(saved.claimCode),
            )
        }

    /**
     * 사용자가 claim_code로 기기를 자기 계정에 연결합니다.
     * 성공 시 배치 발급 때 선생성된 Device에 주인을 연결하고 프로비저닝 레코드를 claimed 처리합니다.
     *
     * @param userId  현재 로그인 사용자 ID
     * @param rawCode 입력된 claim code(하이픈·대소문자 무관)
     * @param name    기기 이름(선택, 미입력 시 기본값)
     * @return 연결된 기기 정보 (device_key 미포함 — 사용자에게 노출 금지)
     * @throws BusinessException 코드 없음(404) / 이미 사용됨(409) / 사용자 없음(404) / 기기 없음(404)
     */
    @Transactional
    fun claim(userId: UUID, rawCode: String, name: String?): DeviceResponse {
        val code = normalizeClaimCode(rawCode)
        // 잠그고 읽는다. 아래의 "이미 쓴 코드인가" 검사와 그 뒤의 쓰기가 한 덩어리로 돌아야
        // 같은 코드로 동시에 들어온 두 요청이 둘 다 통과하는 일이 없다.
        // 잠금 없이 두면 둘 다 성공 응답을 받고, 기기 주인은 나중에 커밋한 쪽 하나뿐이다.
        val provisioning = provisioningRepository.findByClaimCodeForUpdate(code)
            ?: throw BusinessException("CLAIM_CODE_NOT_FOUND", "등록 코드를 찾을 수 없습니다.", HttpStatus.NOT_FOUND)
        if (provisioning.isClaimed) {
            throw BusinessException("CLAIM_CODE_ALREADY_USED", "이미 등록에 사용된 코드입니다.", HttpStatus.CONFLICT)
        }
        val user = userRepository.findById(userId).orElseThrow {
            BusinessException("USER_NOT_FOUND", "사용자를 찾을 수 없습니다.", HttpStatus.NOT_FOUND)
        }
        // 제조 시 미리 만든 미claim Device를 device_key로 찾아 주인만 붙인다(신규 생성 안 함).
        val device = deviceRepository.findByDeviceKey(provisioning.deviceKey)
            ?: throw BusinessException("DEVICE_NOT_FOUND", "기기를 찾을 수 없습니다.", HttpStatus.NOT_FOUND)
        if (device.user != null) {
            throw BusinessException("CLAIM_CODE_ALREADY_USED", "이미 등록에 사용된 코드입니다.", HttpStatus.CONFLICT)
        }
        device.user = user
        if (!name.isNullOrBlank()) device.name = name
        provisioning.claimedAt = OffsetDateTime.now()
        provisioning.claimedDeviceId = device.id

        // 사용자에게 raw device_key를 노출하지 않는다(프로비저닝 모델의 핵심).
        return DeviceResponse.from(device)
    }

    /**
     * device_key를 재발급한다(분실·유출 대응). 새 고유 key로 provisioning과 연결 device를 갱신하고
     * 옛 key는 무효화된다. 재발급 후 그 기기는 새 key로 다시 플래시해야 재연결된다.
     *
     * @return 새 device_key(raw, 1회 노출)
     * @throws BusinessException 프로비저닝 없음(404) / 관리자 없음(404)
     */
    @Transactional
    fun reissue(actorId: UUID, provisioningId: UUID, ip: String?): ReissueResponse {
        // claim 과 같은 행을 건드리므로 같은 잠금을 쓴다. 진행 중인 claim 이 있으면 기다린다.
        val provisioning = provisioningRepository.findByIdForUpdate(provisioningId)
            ?: throw BusinessException("PROVISIONING_NOT_FOUND", "발급 기록을 찾을 수 없습니다.", HttpStatus.NOT_FOUND)
        val actor = userRepository.findById(actorId).orElseThrow {
            BusinessException("USER_NOT_FOUND", "사용자를 찾을 수 없습니다.", HttpStatus.NOT_FOUND)
        }
        val newKey = generateUniqueDeviceKey()
        val device = deviceRepository.findByDeviceKey(provisioning.deviceKey) // 없을 수 있음(옛 미claim)
        provisioning.deviceKey = newKey
        device?.deviceKey = newKey
        adminAuditService.record(
            adminId = actorId,
            adminEmail = actor.email,
            action = AuditAction.DEVICE_KEY_REISSUE,
            targetType = "DEVICE",
            targetId = device?.id,
            detail = """{"provisioningId":"$provisioningId"}""", // key raw는 로그 금지
            ip = ip,
        )
        return ReissueResponse(
            deviceId = device?.id,
            deviceKey = newKey,
            claimCode = formatClaimCode(provisioning.claimCode),
        )
    }

    /**
     * 중복되지 않는 device_key를 생성합니다(UUID 32자리 hex).
     * 프로비저닝 테이블과 활성 기기 양쪽에서 고유해야 합니다.
     */
    private fun generateUniqueDeviceKey(): String {
        var key: String
        do {
            key = UUID.randomUUID().toString().replace("-", "")
        } while (provisioningRepository.existsByDeviceKey(key) || deviceRepository.existsByDeviceKeyAndIsActiveTrue(key))
        return key
    }

    /** 중복되지 않는 claim code를 생성합니다. */
    private fun generateUniqueClaimCode(): String {
        var code: String
        do {
            code = randomClaimCode()
        } while (provisioningRepository.existsByClaimCode(code))
        return code
    }

    /** 혼동 문자를 제외한 알파벳에서 CLAIM_CODE_LENGTH 길이의 코드를 생성합니다(SecureRandom). */
    private fun randomClaimCode(): String =
        buildString {
            repeat(CLAIM_CODE_LENGTH) { append(CLAIM_ALPHABET[secureRandom.nextInt(CLAIM_ALPHABET.length)]) }
        }

    /** 입력 정규화: 대문자로 올리고 영숫자만 남긴다(하이픈·공백 제거). */
    private fun normalizeClaimCode(raw: String): String =
        raw.uppercase().filter { it.isLetterOrDigit() }

    /** 표시용 4-4 하이픈 포맷(예: ABCD-2345). */
    private fun formatClaimCode(code: String): String =
        if (code.length == CLAIM_CODE_LENGTH) "${code.take(4)}-${code.takeLast(4)}" else code
}
