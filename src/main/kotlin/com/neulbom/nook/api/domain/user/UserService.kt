package com.neulbom.nook.api.domain.user

import com.neulbom.nook.api.domain.user.dto.UserResponse
import com.neulbom.nook.api.domain.user.dto.UserUpdateRequest
import com.neulbom.nook.api.global.exception.BusinessException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * 사용자 프로필 조회 및 수정을 담당하는 서비스.
 */
@Service
@Transactional(readOnly = true)
class UserService(
    private val userRepository: UserRepository,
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
     *
     * @param userId  요청 사용자 ID
     * @param request 수정 요청 (닉네임)
     * @return 수정된 UserResponse
     * @throws BusinessException 사용자를 찾을 수 없는 경우
     */
    @Transactional
    fun updateMe(userId: UUID, request: UserUpdateRequest): UserResponse {
        val user = findActiveUser(userId)
        user.nickname = request.nickname
        return UserResponse.from(user)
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
