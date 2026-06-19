package com.neulbom.nook.api.domain.user

import com.neulbom.nook.api.global.entity.BaseEntity
import jakarta.persistence.*
import java.util.UUID

/**
 * 사용자 계정 엔티티.
 *
 * @property email       로그인 이메일 (Unique)
 * @property passwordHash BCrypt 해시된 비밀번호
 * @property nickname    서비스 내 표시 이름
 * @property role        권한 (USER, ADMIN)
 * @property isDeleted   소프트 삭제 여부
 */
@Entity
@Table(name = "users")
class User(
    @Column(nullable = false, unique = true)
    val email: String,

    @Column(name = "password_hash", nullable = false)
    var passwordHash: String,

    @Column(nullable = false)
    var nickname: String,

    @Column(nullable = false)
    var role: String = UserRole.USER.name,

    @Column(name = "is_deleted", nullable = false)
    var isDeleted: Boolean = false,
) : BaseEntity() {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null
}
