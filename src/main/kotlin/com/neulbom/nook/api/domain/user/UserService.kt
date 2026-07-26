package com.neulbom.nook.api.domain.user

import com.neulbom.nook.api.domain.auth.RefreshTokenRepository
import com.neulbom.nook.api.domain.device.DeviceService
import com.neulbom.nook.api.domain.user.dto.UserResponse
import com.neulbom.nook.api.domain.user.dto.UserUpdateRequest
import com.neulbom.nook.api.global.exception.BusinessException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * 사용자 프로필 조회/수정 및 회원 탈퇴를 담당하는 서비스.
 */
@Service
@Transactional(readOnly = true)
class UserService(
    private val userRepository: UserRepository,
    private val deviceService: DeviceService,
    private val refreshTokenRepository: RefreshTokenRepository,
) {

    /**
     * 현재 로그인한 사용자의 프로필을 조회합니다.
     *
     * @param userId 요청 사용자 ID
     * @return UserResponse
     * @throws BusinessException 사용자를 찾을 수 없는 경우
     */
    fun getMe(userId: UUID): UserResponse {
        val user = findActiveUser(userId)
        return UserResponse.from(user)
    }

    /**
     * 현재 로그인한 사용자의 닉네임을 수정합니다.
     * 다른 활성 사용자와 중복된 닉네임은 사용할 수 없습니다.
     *
     * @param userId  요청 사용자 ID
     * @param request 수정 요청 (닉네임)
     * @return 수정된 UserResponse
     * @throws BusinessException 사용자를 찾을 수 없거나 닉네임 중복인 경우
     */
    @Transactional
    fun updateMe(userId: UUID, request: UserUpdateRequest): UserResponse {
        val user = findActiveUser(userId)
        if (userRepository.existsByNicknameActiveExcluding(request.nickname, userId)) {
            throw BusinessException("NICKNAME_DUPLICATE", "이미 사용 중인 닉네임입니다.")
        }
        user.nickname = request.nickname
        return UserResponse.from(user)
    }

    /**
     * 회원 탈퇴 처리. 아래 순서로 진행됩니다:
     * 1. 소유 기기 전체 비활성화 + 급수 스케줄 취소
     * 2. Refresh 토큰 전체 무효화
     * 3. 사용자 소프트 삭제 (is_deleted = true)
     *
     * 탈퇴 후 동일 ESP32를 다른 사용자가 재등록하면 새 Device 레코드가 생성됩니다.
     * 기존 센서 데이터는 이전 Device 레코드에 연결된 채로 보존됩니다.
     *
     * @param userId 탈퇴할 사용자 ID
     * @throws BusinessException 사용자를 찾을 수 없는 경우
     */
    @Transactional
    fun withdraw(userId: UUID) {
        val user = findActiveUser(userId)
        if (user.role == "ADMIN") {
            throw BusinessException(
                "ADMIN_CANNOT_WITHDRAW",
                "관리자 계정은 스스로 탈퇴할 수 없습니다. 다른 관리자에게 문의하세요.",
                HttpStatus.CONFLICT,
            )
        }
        deviceService.deactivateAllByUserId(userId)
        refreshTokenRepository.deleteAllByUserId(userId)
        user.isDeleted = true
    }

    /**
     * 활성 상태인 사용자를 조회합니다.
     * 소프트 삭제된 사용자는 조회 불가합니다.
     *
     * @param userId 사용자 UUID
     * @return User 엔티티
     * @throws BusinessException 사용자 없음 또는 삭제된 경우
     */
    private fun findActiveUser(userId: UUID): User =
        userRepository.findById(userId)
            .filter { !it.isDeleted }
            .orElseThrow { BusinessException("USER_NOT_FOUND", "사용자를 찾을 수 없습니다.", HttpStatus.NOT_FOUND) }
}
