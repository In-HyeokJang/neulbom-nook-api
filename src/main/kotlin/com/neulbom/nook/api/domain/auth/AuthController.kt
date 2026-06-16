package com.neulbom.nook.api.domain.auth

import com.neulbom.nook.api.domain.auth.dto.LoginRequest
import com.neulbom.nook.api.domain.auth.dto.RefreshRequest
import com.neulbom.nook.api.domain.auth.dto.SignupRequest
import com.neulbom.nook.api.domain.auth.dto.TokenResponse
import com.neulbom.nook.api.global.response.ApiResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse as SwaggerApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirements
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*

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
}
