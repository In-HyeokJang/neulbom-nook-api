package com.neulbom.nook.api.domain.user.dto

import com.neulbom.nook.api.domain.user.User
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 사용자 프로필 응답 DTO.
 *
 * @property id        사용자 UUID
 * @property email     이메일
 * @property nickname  표시 이름
 * @property role      권한
 * @property createdAt 가입 일시
 */
data class UserResponse(
    val id: UUID,
    val email: String,
    val nickname: String,
    val role: String,
    val createdAt: OffsetDateTime,
) {
    companion object {
        /**
         * User 엔티티를 UserResponse DTO로 변환합니다.
         *
         * @param user 변환할 User 엔티티
         * @return UserResponse DTO
         */
        fun from(user: User) = UserResponse(
            id = user.id!!,
            email = user.email,
            nickname = user.nickname,
            role = user.role,
            createdAt = user.createdAt,
        )
    }
}
