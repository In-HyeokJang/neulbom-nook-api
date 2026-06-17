package com.neulbom.nook.api.domain.user

/**
 * 사용자 권한 열거형.
 * Spring Security의 ROLE_ prefix 없이 저장하고, 필요 시 "ROLE_$name" 형태로 변환한다.
 */
enum class UserRole {
    USER,
    ADMIN,
}
