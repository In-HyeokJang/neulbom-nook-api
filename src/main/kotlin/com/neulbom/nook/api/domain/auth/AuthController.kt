package com.neulbom.nook.api.domain.auth

import com.neulbom.nook.api.domain.auth.dto.LoginRequest
import com.neulbom.nook.api.domain.auth.dto.RefreshRequest
import com.neulbom.nook.api.domain.auth.dto.SignupRequest
import com.neulbom.nook.api.domain.auth.dto.TokenResponse
import com.neulbom.nook.api.global.response.ApiResponse
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/v1/auth")
class AuthController(private val authService: AuthService) {

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    fun signup(@Valid @RequestBody request: SignupRequest): ApiResponse<TokenResponse> =
        ApiResponse.ok(authService.signup(request))

    @PostMapping("/login")
    fun login(@Valid @RequestBody request: LoginRequest): ApiResponse<TokenResponse> =
        ApiResponse.ok(authService.login(request))

    @PostMapping("/refresh")
    fun refresh(@Valid @RequestBody request: RefreshRequest): ApiResponse<TokenResponse> =
        ApiResponse.ok(authService.refresh(request.refreshToken))
}
