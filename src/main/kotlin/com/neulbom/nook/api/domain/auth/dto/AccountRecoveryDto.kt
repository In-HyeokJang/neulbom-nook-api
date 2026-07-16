package com.neulbom.nook.api.domain.auth.dto

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

/**
 * 아이디(이메일) 찾기 요청 — 이름 + 전화번호로 본인 확인.
 */
data class FindEmailRequest(
    @field:NotBlank(message = "이름을 입력해 주세요.")
    val name: String,

    @field:NotBlank(message = "휴대폰 번호를 입력해 주세요.")
    @field:Pattern(regexp = "^0\\d{9,10}$", message = "휴대폰 번호는 숫자만 10~11자리로 입력해 주세요.")
    val phone: String,
)

/**
 * 아이디 찾기 응답 — 마스킹된 이메일 목록.
 *
 * @property emails 일치하는 계정의 마스킹된 이메일 (없으면 빈 목록)
 */
data class FindEmailResponse(
    val emails: List<String>,
)

/**
 * 비밀번호 재설정 요청 (링크 발송 단계).
 */
data class PasswordResetRequest(
    @field:NotBlank @field:Email
    val email: String,
)

/**
 * 비밀번호 재설정 수행 (새 비밀번호 설정 단계).
 */
data class PasswordResetConfirmRequest(
    @field:NotBlank(message = "재설정 토큰이 필요합니다.")
    val token: String,

    @field:NotBlank @field:Size(min = 8, message = "비밀번호는 8자 이상이어야 합니다.")
    val newPassword: String,
)

/**
 * 중복 확인 응답.
 *
 * @property available 사용 가능하면 true (= 중복 아님)
 */
data class AvailabilityResponse(
    val available: Boolean,
)
