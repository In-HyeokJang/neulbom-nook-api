package com.neulbom.nook.api.domain.auth.dto

import jakarta.validation.constraints.AssertTrue
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

/**
 * 회원가입 요청 DTO.
 *
 * @property email    로그인 이메일 (ASCII만 — 한글 등 비ASCII 불가)
 * @property password 비밀번호 (8자 이상)
 * @property nickname 서비스 내 표시 이름 (2~20자, 기본값: 이메일 @ 앞부분)
 * @property name     실명 (아이디 찾기 본인 확인용)
 * @property phone    휴대폰 번호 (숫자만, 10~11자리)
 * @property agreeTerms     이용약관 동의 (필수 — false면 가입 거부)
 * @property agreePrivacy   개인정보 수집·이용 동의 (필수 — false면 가입 거부)
 * @property agreeMarketing 마케팅 수신 동의 (선택)
 */
data class SignupRequest(
    // @Email 만으로는 '가나다@naver.com' 같은 비ASCII 주소가 통과한다(RFC상 국제화 주소는 유효).
    // 실제 메일 발송이 불가능하고 사용자의 오입력일 가능성이 높으므로 ASCII 출력 가능 문자로 제한한다.
    // 프론트에서도 막지만 서버 검증이 없으면 API 직접 호출로 우회되므로 여기서도 막는다.
    @field:NotBlank
    @field:Email
    @field:Pattern(
        regexp = "^[\\x21-\\x7E]+$",
        message = "이메일에는 한글을 사용할 수 없습니다. 영문·숫자로 입력해 주세요.",
    )
    val email: String,

    @field:NotBlank @field:Size(min = 8, message = "비밀번호는 8자 이상이어야 합니다.")
    val password: String,

    @field:Size(min = 2, max = 20, message = "닉네임은 2~20자이어야 합니다.")
    val nickname: String? = null,

    @field:NotBlank(message = "이름을 입력해 주세요.")
    @field:Size(max = 50, message = "이름은 50자 이하여야 합니다.")
    val name: String,

    // 하이픈 없는 숫자만 받는다. 프론트에서 정규화해 보낸다.
    @field:NotBlank(message = "휴대폰 번호를 입력해 주세요.")
    @field:Pattern(
        regexp = "^0\\d{9,10}$",
        message = "휴대폰 번호는 숫자만 10~11자리로 입력해 주세요.",
    )
    val phone: String,

    val agreeTerms: Boolean = false,

    val agreePrivacy: Boolean = false,

    val agreeMarketing: Boolean = false,
) {
    /**
     * 필수 약관 동의 검증.
     * 프론트에서 약관 페이지를 통과해야 가입 화면에 오지만, API 직접 호출로 우회 가능하므로
     * 서버에서도 미동의 요청을 거부한다.
     */
    @AssertTrue(message = "이용약관에 동의해야 가입할 수 있습니다.")
    fun isTermsAccepted(): Boolean = agreeTerms

    @AssertTrue(message = "개인정보 수집·이용에 동의해야 가입할 수 있습니다.")
    fun isPrivacyAccepted(): Boolean = agreePrivacy
}
