package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.admin.dto.AdminUserResponse
import com.neulbom.nook.api.domain.admin.dto.PasswordResetTriggerResponse
import com.neulbom.nook.api.domain.auth.AuthService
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
    private val authService: AuthService,
) {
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

    /**
     * 비밀번호 강제 초기화 — 대상에게 **재설정 메일을 보낸다**. 비밀번호 자체는 건드리지 않는다.
     *
     * 관리자가 평문 임시 비밀번호를 발급받는 방식은 쓰지 않는다. 그 방식이면 관리자가 사용자의
     * 로그인 수단을 알게 되고(사실상 사칭 가능), 그 평문이 관리자 화면·전달 경로(카톡·메모)에
     * 그대로 남는다. 새 비밀번호는 본인만 정할 수 있어야 한다.
     *
     * 기존 세션은 여기서 끊는다 — 계정 탈취 대응으로 눌렀을 때 공격자 세션이 재설정 완료까지
     * 살아있으면 안 된다. 비밀번호는 그대로이므로 본인은 다시 로그인할 수 있다.
     */
    @Transactional
    fun resetPassword(actorId: UUID, targetId: UUID, ip: String?): PasswordResetTriggerResponse {
        val actor = loadUser(actorId)
        val target = loadUser(targetId)
        if (target.isDeleted) {
            throw BusinessException(
                "USER_DELETED",
                "삭제된 계정에는 재설정 메일을 보낼 수 없습니다.",
                HttpStatus.CONFLICT,
            )
        }
        authService.issuePasswordResetLink(target)
        refreshTokenRepository.deleteAllByUserId(targetId) // 기존 세션 무효화
        adminAuditService.record(
            adminId = actorId, adminEmail = actor.email,
            action = AuditAction.USER_PASSWORD_RESET, targetType = "USER", targetId = targetId,
            detail = """{"method":"RESET_LINK"}""", ip = ip, // 토큰은 로그에 남기지 않는다.
        )
        return PasswordResetTriggerResponse(
            email = target.email,
            expiresInMinutes = AuthService.RESET_TOKEN_TTL_MINUTES,
        )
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
