package com.neulbom.nook.api.domain.auth

import com.neulbom.nook.api.domain.auth.dto.LoginRequest
import com.neulbom.nook.api.domain.auth.dto.SignupRequest
import com.neulbom.nook.api.domain.auth.dto.TokenResponse
import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.exception.BusinessException
import com.neulbom.nook.api.global.jwt.JwtProperties
import com.neulbom.nook.api.global.jwt.JwtTokenProvider
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

@Service
@Transactional
class AuthService(
    private val userRepository: UserRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val passwordEncoder: PasswordEncoder,
    private val jwtTokenProvider: JwtTokenProvider,
    private val jwtProperties: JwtProperties,
) {

    fun signup(request: SignupRequest): TokenResponse {
        if (userRepository.existsByEmail(request.email)) {
            throw BusinessException("EMAIL_DUPLICATE", "이미 사용 중인 이메일입니다.")
        }
        val user = userRepository.save(
            User(email = request.email, passwordHash = passwordEncoder.encode(request.password)!!)
        )
        return issueTokens(user)
    }

    fun login(request: LoginRequest): TokenResponse {
        val user = userRepository.findByEmail(request.email)
            ?: throw BusinessException("INVALID_CREDENTIALS", "이메일 또는 비밀번호가 올바르지 않습니다.", HttpStatus.UNAUTHORIZED)
        if (!passwordEncoder.matches(request.password, user.passwordHash)) {
            throw BusinessException("INVALID_CREDENTIALS", "이메일 또는 비밀번호가 올바르지 않습니다.", HttpStatus.UNAUTHORIZED)
        }
        return issueTokens(user)
    }

    fun refresh(tokenValue: String): TokenResponse {
        val stored = refreshTokenRepository.findByToken(tokenValue)
            ?: throw BusinessException("INVALID_TOKEN", "유효하지 않은 토큰입니다.", HttpStatus.UNAUTHORIZED)
        if (stored.expiresAt.isBefore(OffsetDateTime.now())) {
            refreshTokenRepository.delete(stored)
            throw BusinessException("TOKEN_EXPIRED", "토큰이 만료되었습니다.", HttpStatus.UNAUTHORIZED)
        }
        refreshTokenRepository.delete(stored)
        return issueTokens(stored.user)
    }

    private fun issueTokens(user: User): TokenResponse {
        val userId = user.id!!
        val accessToken = jwtTokenProvider.createAccessToken(userId)
        val refreshTokenValue = jwtTokenProvider.createRefreshToken(userId)
        refreshTokenRepository.save(
            RefreshToken(
                user = user,
                token = refreshTokenValue,
                expiresAt = OffsetDateTime.now().plus(jwtProperties.refreshTokenExpiry, ChronoUnit.MILLIS),
            )
        )
        return TokenResponse(accessToken = accessToken, refreshToken = refreshTokenValue)
    }
}
