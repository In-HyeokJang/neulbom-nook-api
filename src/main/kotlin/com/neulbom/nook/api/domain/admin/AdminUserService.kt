package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.admin.dto.AdminUserResponse
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.exception.BusinessException
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** 관리자 사용자 관리 서비스. 변경 작업(Task 4~6)은 감사 로그를 남긴다. */
@Service
@Transactional(readOnly = true)
class AdminUserService(
    private val userRepository: UserRepository,
    private val adminAuditService: com.neulbom.nook.api.domain.admin.AdminAuditService,
    private val refreshTokenRepository: com.neulbom.nook.api.domain.auth.RefreshTokenRepository,
    private val deviceService: com.neulbom.nook.api.domain.device.DeviceService,
    private val passwordEncoder: org.springframework.security.crypto.password.PasswordEncoder,
) {
    private val secureRandom = java.security.SecureRandom()

    fun list(q: String?, pageable: Pageable): Page<AdminUserResponse> =
        userRepository.searchForAdmin(q, pageable).map(AdminUserResponse::from)

    fun get(id: UUID): AdminUserResponse =
        AdminUserResponse.from(loadUser(id))

    /** 소프트삭제 포함 조회(관리자는 삭제된 계정도 상세를 볼 수 있어야 한다). */
    internal fun loadUser(id: UUID) =
        userRepository.findById(id)
            .orElseThrow { BusinessException("USER_NOT_FOUND", "사용자를 찾을 수 없습니다.", HttpStatus.NOT_FOUND) }

    @Transactional
    fun changeRole(actorId: UUID, targetId: UUID, newRole: String, ip: String?): AdminUserResponse {
        forbidSelfAction(actorId, targetId)
        val actor = loadUser(actorId)
        val target = loadUser(targetId)
        val before = target.role
        target.role = newRole
        adminAuditService.record(
            adminId = actorId, adminEmail = actor.email,
            action = AuditAction.USER_ROLE_CHANGE, targetType = "USER", targetId = targetId,
            detail = """{"before":"$before","after":"$newRole"}""", ip = ip,
        )
        return AdminUserResponse.from(target)
    }

    @Transactional
    fun setActive(actorId: UUID, targetId: UUID, active: Boolean, ip: String?): AdminUserResponse {
        if (!active) forbidSelfAction(actorId, targetId)
        val actor = loadUser(actorId)
        val target = loadUser(targetId)
        target.isActive = active
        if (!active) {
            // 정지 즉시 기존 세션 무효화 — 안 그러면 살아있는 refresh로 무한 연장 가능.
            refreshTokenRepository.deleteAllByUserId(targetId)
        }
        adminAuditService.record(
            adminId = actorId, adminEmail = actor.email,
            action = if (active) AuditAction.USER_ACTIVATE else AuditAction.USER_SUSPEND,
            targetType = "USER", targetId = targetId,
            detail = """{"active":$active}""", ip = ip,
        )
        return AdminUserResponse.from(target)
    }

    @Transactional
    fun softDelete(actorId: UUID, targetId: UUID, ip: String?) {
        forbidSelfAction(actorId, targetId)
        val actor = loadUser(actorId)
        val target = loadUser(targetId)
        deviceService.deactivateAllByUserId(targetId)
        refreshTokenRepository.deleteAllByUserId(targetId)
        target.isDeleted = true
        adminAuditService.record(
            adminId = actorId, adminEmail = actor.email,
            action = AuditAction.USER_DELETE, targetType = "USER", targetId = targetId,
            detail = """{"email":"${target.email}"}""", ip = ip,
        )
    }

    @Transactional
    fun resetPassword(actorId: UUID, targetId: UUID, ip: String?): String {
        val actor = loadUser(actorId)
        val target = loadUser(targetId)
        val temp = generateTempPassword()
        target.passwordHash = passwordEncoder.encode(temp)!!
        refreshTokenRepository.deleteAllByUserId(targetId) // 기존 세션 무효화
        adminAuditService.record(
            adminId = actorId, adminEmail = actor.email,
            action = AuditAction.USER_PASSWORD_RESET, targetType = "USER", targetId = targetId,
            detail = null, ip = ip, // 임시 비번은 로그에 남기지 않는다.
        )
        return temp
    }

    /** 관리자용 임시 비밀번호(12자, 영숫자). 암호학적 난수(SecureRandom) 사용. */
    private fun generateTempPassword(): String {
        val chars = ('A'..'Z') + ('a'..'z') + ('0'..'9')
        return (1..12).map { chars[secureRandom.nextInt(chars.size)] }.joinToString("")
    }

    /** 관리자가 자기 자신에게 위험한 조치(강등/정지/삭제)를 하는 것을 막는다. */
    private fun forbidSelfAction(actorId: UUID, targetId: UUID) {
        if (actorId == targetId) {
            throw BusinessException(
                "SELF_FORBIDDEN",
                "본인 계정에는 이 작업을 할 수 없습니다.",
                HttpStatus.CONFLICT,
            )
        }
    }
}
