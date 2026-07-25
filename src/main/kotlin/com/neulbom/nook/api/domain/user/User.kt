package com.neulbom.nook.api.domain.user

import com.neulbom.nook.api.global.entity.BaseEntity
import jakarta.persistence.*
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 사용자 계정 엔티티.
 *
 * @property email       로그인 이메일 (Unique)
 * @property passwordHash BCrypt 해시된 비밀번호
 * @property nickname    서비스 내 표시 이름
 * @property role        권한 (USER, ADMIN)
 * @property isDeleted   소프트 삭제 여부
 * @property isActive    계정 활성 여부. 관리자가 정지하면 false → 로그인 차단.
 * @property name        실명 — 아이디 찾기 본인 확인용. 기존 가입자는 null일 수 있다.
 * @property phone       휴대폰 번호(숫자만) — 아이디 찾기 본인 확인용. 기존 가입자는 null일 수 있다.
 * @property termsAgreedAt     이용약관 동의 시각 (필수 약관, null=미동의)
 * @property privacyAgreedAt   개인정보 수집·이용 동의 시각 (필수 약관, null=미동의)
 * @property marketingAgreedAt 마케팅 수신 동의 시각 (선택, null=미동의)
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

    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,

    // 신규 가입은 애플리케이션 레이어에서 필수로 강제하지만, 기존 가입자에게는 값이 없어
    // 컬럼 자체는 nullable 이다. (V15 참조)
    @Column(name = "name")
    var name: String? = null,

    @Column(name = "phone")
    var phone: String? = null,

    @Column(name = "terms_agreed_at")
    var termsAgreedAt: OffsetDateTime? = null,

    @Column(name = "privacy_agreed_at")
    var privacyAgreedAt: OffsetDateTime? = null,

    @Column(name = "marketing_agreed_at")
    var marketingAgreedAt: OffsetDateTime? = null,
) : BaseEntity() {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null
}
