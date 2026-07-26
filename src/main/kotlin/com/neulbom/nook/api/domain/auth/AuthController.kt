package com.neulbom.nook.api.domain.auth

import com.neulbom.nook.api.domain.auth.dto.AvailabilityResponse
import com.neulbom.nook.api.domain.auth.dto.FindEmailRequest
import com.neulbom.nook.api.domain.auth.dto.FindEmailResponse
import com.neulbom.nook.api.domain.auth.dto.LoginRequest
import com.neulbom.nook.api.domain.auth.dto.PasswordResetConfirmRequest
import com.neulbom.nook.api.domain.auth.dto.PasswordResetRequest
import com.neulbom.nook.api.domain.auth.dto.RefreshRequest
import com.neulbom.nook.api.domain.auth.dto.SignupRequest
import com.neulbom.nook.api.domain.auth.dto.TokenResponse
import com.neulbom.nook.api.domain.auth.dto.VerifyPasswordRequest
import com.neulbom.nook.api.global.exception.BusinessException
import com.neulbom.nook.api.global.response.ApiResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse as SwaggerApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirements
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.*
import java.util.UUID

/**
 * 인증 관련 API 컨트롤러.
 * 회원가입, 로그인, 토큰 갱신을 처리합니다.
 */
@Tag(name = "Auth", description = "회원가입 / 로그인 / 토큰 갱신")
@RestController
@RequestMapping("/api/v1/auth")
class AuthController(private val authService: AuthService) {

    /**
     * 회원가입. 이메일 + 비밀번호(8자 이상)로 신규 계정을 생성합니다.
     *
     * @param request 이메일, 비밀번호
     * @return Access/Refresh 토큰 쌍
     */
    @Operation(summary = "회원가입", description = "이메일과 비밀번호로 계정을 생성하고 토큰을 반환합니다.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "201", description = "가입 성공 — Access/Refresh 토큰 반환"),
        SwaggerApiResponse(responseCode = "400", description = "이메일 중복 또는 유효성 오류 (EMAIL_DUPLICATE / VALIDATION_ERROR)"),
    )
    @SecurityRequirements
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    fun signup(@Valid @RequestBody request: SignupRequest): ApiResponse<TokenResponse> =
        ApiResponse.ok(authService.signup(request))

    /**
     * 로그인. 이메일 + 비밀번호를 검증하고 토큰을 발급합니다.
     *
     * @param request 이메일, 비밀번호
     * @return Access/Refresh 토큰 쌍
     */
    @Operation(summary = "로그인", description = "이메일과 비밀번호를 검증하고 토큰을 반환합니다.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "로그인 성공 — Access/Refresh 토큰 반환"),
        SwaggerApiResponse(responseCode = "401", description = "이메일 또는 비밀번호 불일치 (INVALID_CREDENTIALS)"),
    )
    @SecurityRequirements
    @PostMapping("/login")
    fun login(@Valid @RequestBody request: LoginRequest): ApiResponse<TokenResponse> =
        ApiResponse.ok(authService.login(request))

    /**
     * 토큰 갱신. Refresh 토큰으로 새로운 Access/Refresh 토큰을 발급합니다.
     *
     * @param request 기존 refreshToken
     * @return 새 Access/Refresh 토큰 쌍
     */
    @Operation(summary = "토큰 갱신", description = "Refresh 토큰으로 새 토큰 쌍을 발급합니다. 기존 Refresh 토큰은 만료됩니다.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "갱신 성공 — 새 Access/Refresh 토큰 반환"),
        SwaggerApiResponse(responseCode = "401", description = "유효하지 않거나 만료된 토큰 (INVALID_TOKEN / TOKEN_EXPIRED)"),
    )
    @SecurityRequirements
    @PostMapping("/refresh")
    fun refresh(@Valid @RequestBody request: RefreshRequest): ApiResponse<TokenResponse> =
        ApiResponse.ok(authService.refresh(request.refreshToken))

    /**
     * 로그아웃. 현재 사용자의 모든 Refresh 토큰을 폐기합니다.
     * Access Token은 만료될 때까지 유효하므로 클라이언트에서 즉시 파기해야 합니다.
     */
    @Operation(summary = "로그아웃", description = "서버에 저장된 Refresh 토큰을 모두 폐기합니다.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "204", description = "로그아웃 성공"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
    )
    @DeleteMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun logout() {
        val userId = UUID.fromString(SecurityContextHolder.getContext().authentication!!.name)
        authService.logout(userId)
    }

    /**
     * 이메일 중복 확인. (회원가입 화면에서 입력 중 실시간 확인)
     *
     * @param email 확인할 이메일
     * @return 사용 가능 여부
     */
    @Operation(summary = "이메일 중복 확인", description = "가입 가능한 이메일인지 확인합니다.")
    @SecurityRequirements
    @GetMapping("/check-email")
    fun checkEmail(@RequestParam email: String): ApiResponse<AvailabilityResponse> =
        ApiResponse.ok(AvailabilityResponse(authService.isEmailAvailable(email)))

    /**
     * 닉네임 중복 확인. (회원가입 화면에서 입력 중 실시간 확인)
     *
     * @param nickname 확인할 닉네임
     * @return 사용 가능 여부
     */
    @Operation(summary = "닉네임 중복 확인", description = "사용 가능한 닉네임인지 확인합니다.")
    @SecurityRequirements
    @GetMapping("/check-nickname")
    fun checkNickname(@RequestParam nickname: String): ApiResponse<AvailabilityResponse> =
        ApiResponse.ok(AvailabilityResponse(authService.isNicknameAvailable(nickname)))

    /**
     * 아이디(이메일) 찾기. 이름 + 전화번호로 본인 확인 후 마스킹된 이메일을 반환합니다.
     *
     * 일치하는 계정이 없어도 200 + 빈 목록을 반환한다(404가 아님).
     *
     * @param request 이름, 전화번호
     * @return 마스킹된 이메일 목록
     */
    @Operation(
        summary = "아이디(이메일) 찾기",
        description = "이름과 휴대폰 번호가 일치하는 계정의 이메일을 마스킹해 반환합니다. 없으면 빈 목록.",
    )
    @SecurityRequirements
    @PostMapping("/find-email")
    fun findEmail(@Valid @RequestBody request: FindEmailRequest): ApiResponse<FindEmailResponse> =
        ApiResponse.ok(
            FindEmailResponse(authService.findEmailsByNameAndPhone(request.name, request.phone)),
        )

    /**
     * 비밀번호 재설정 요청. 가입된 이메일이면 재설정 링크를 발송합니다.
     *
     * 계정 존재 여부를 노출하지 않기 위해 미가입 이메일이어도 동일하게 204를 반환한다.
     *
     * @param request 이메일
     */
    @Operation(
        summary = "비밀번호 재설정 요청",
        description = "재설정 링크를 발송합니다. 계정 존재 여부를 노출하지 않기 위해 미가입 이메일도 동일하게 성공 응답합니다.",
    )
    @SecurityRequirements
    @PostMapping("/password/reset-request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun requestPasswordReset(@Valid @RequestBody request: PasswordResetRequest) {
        authService.requestPasswordReset(request.email)
    }

    /**
     * 비밀번호 재설정 수행. 토큰 검증 후 새 비밀번호로 교체합니다.
     *
     * @param request 토큰, 새 비밀번호
     */
    @Operation(summary = "비밀번호 재설정", description = "재설정 토큰을 검증하고 새 비밀번호로 변경합니다. 기존 로그인 세션은 모두 만료됩니다.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "204", description = "재설정 성공"),
        SwaggerApiResponse(responseCode = "400", description = "토큰이 유효하지 않거나 만료됨 (INVALID_RESET_TOKEN)"),
    )
    @SecurityRequirements
    @PostMapping("/password/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun resetPassword(@Valid @RequestBody request: PasswordResetConfirmRequest) {
        authService.resetPassword(request.token, request.newPassword)
    }

    /**
     * 비밀번호 재확인. 민감 작업(예: 회원 탈퇴, 관리자 액션) 전 현재 비밀번호를 재확인합니다.
     *
     * @param request 현재 비밀번호
     */
    @Operation(summary = "비밀번호 재확인", description = "민감 작업 전 현재 비밀번호를 재확인합니다.")
    @PostMapping("/verify-password")
    fun verifyPassword(@Valid @RequestBody request: VerifyPasswordRequest): ApiResponse<Nothing> {
        val ok = authService.verifyPassword(currentUserId(), request.password)
        if (!ok) throw BusinessException("PASSWORD_MISMATCH", "비밀번호가 일치하지 않습니다.", HttpStatus.UNAUTHORIZED)
        return ApiResponse.ok()
    }

    /** JWT principal에서 현재 사용자 ID 추출. */
    private fun currentUserId(): UUID =
        UUID.fromString(SecurityContextHolder.getContext().authentication!!.name)
}
