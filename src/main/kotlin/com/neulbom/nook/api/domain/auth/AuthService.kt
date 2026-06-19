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

/**
 * 회원가입, 로그인, 토큰 갱신, 로그아웃을 담당하는 인증 서비스.
 */
@Service
@Transactional
class AuthService(
    private val userRepository: UserRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val passwordEncoder: PasswordEncoder,
    private val jwtTokenProvider: JwtTokenProvider,
    private val jwtProperties: JwtProperties,
) {

    /**
     * 회원가입. 이메일 중복 확인 후 계정을 생성하고 토큰을 발급합니다.
     * nickname 미입력 시 이메일 @ 앞부분을 기본값으로 사용합니다.
     *
     * @param request 이메일, 비밀번호, 닉네임(선택)
     * @return Access/Refresh 토큰 쌍
     * @throws BusinessException 이메일 중복 시
     */
    fun signup(request: SignupRequest): TokenResponse {
        if (userRepository.existsByEmail(request.email)) {
            throw BusinessException("EMAIL_DUPLICATE", "이미 사용 중인 이메일입니다.")
        }
        val nickname = request.nickname?.takeIf { it.isNotBlank() }
            ?: request.email.substringBefore("@")
        if (userRepository.existsByNicknameActive(nickname)) {
            throw BusinessException("NICKNAME_DUPLICATE", "이미 사용 중인 닉네임입니다.")
        }
        val user = userRepository.save(
            User(
                email = request.email,
                passwordHash = passwordEncoder.encode(request.password)!!,
                nickname = nickname,
            ),
        )
        return issueTokens(user)
    }

    /**
     * 로그인. 이메일·비밀번호를 검증하고 토큰을 발급합니다.
     * 소프트 삭제된 계정은 로그인이 거부됩니다.
     *
     * @param request 이메일, 비밀번호
     * @return Access/Refresh 토큰 쌍
     * @throws BusinessException 자격증명 불일치 또는 삭제된 계정
     */
    fun login(request: LoginRequest): TokenResponse {
        val user = userRepository.findByEmailAndIsDeletedFalse(request.email)
            ?: throw BusinessException("INVALID_CREDENTIALS", "이메일 또는 비밀번호가 올바르지 않습니다.", HttpStatus.UNAUTHORIZED)
        if (!passwordEncoder.matches(request.password, user.passwordHash)) {
            throw BusinessException("INVALID_CREDENTIALS", "이메일 또는 비밀번호가 올바르지 않습니다.", HttpStatus.UNAUTHORIZED)
        }
        return issueTokens(user)
    }

    /**
     * Refresh 토큰으로 새 토큰 쌍을 발급합니다.
     * 사용된 Refresh 토큰은 즉시 폐기됩니다 (1회용).
     *
     * @param tokenValue 기존 refreshToken 값
     * @return 새 Access/Refresh 토큰 쌍
     * @throws BusinessException 유효하지 않거나 만료된 토큰
     */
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

    /**
     * 로그아웃. 해당 사용자의 모든 Refresh 토큰을 폐기합니다.
     * 이미 만료된 토큰이나 존재하지 않는 토큰으로 요청해도 정상 처리합니다.
     *
     * @param userId 로그아웃할 사용자 ID
     */
    fun logout(userId: java.util.UUID) {
        refreshTokenRepository.deleteAllByUserId(userId)
    }

    /**
     * Access + Refresh 토큰을 발급하고 Refresh 토큰을 DB에 저장합니다.
     *
     * @param user 토큰 발급 대상 사용자
     * @return TokenResponse
     */
    private fun issueTokens(user: User): TokenResponse {
        val userId = user.id!!
        val accessToken = jwtTokenProvider.createAccessToken(userId)
        val refreshTokenValue = jwtTokenProvider.createRefreshToken(userId)
        refreshTokenRepository.save(
            RefreshToken(
                user = user,
                token = refreshTokenValue,
                expiresAt = OffsetDateTime.now().plus(jwtProperties.refreshTokenExpiry, ChronoUnit.MILLIS),
            ),
        )
        return TokenResponse(accessToken = accessToken, refreshToken = refreshTokenValue)
    }
}
