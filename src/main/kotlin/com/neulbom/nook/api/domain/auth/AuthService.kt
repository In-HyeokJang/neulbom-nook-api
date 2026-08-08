package com.neulbom.nook.api.domain.auth

import com.neulbom.nook.api.domain.auth.dto.LoginRequest
import com.neulbom.nook.api.domain.auth.dto.SignupRequest
import com.neulbom.nook.api.domain.auth.dto.TokenResponse
import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.exception.BusinessException
import com.neulbom.nook.api.global.jwt.JwtProperties
import com.neulbom.nook.api.global.jwt.JwtTokenProvider
import com.neulbom.nook.api.global.transaction.AfterCommit
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import java.util.Base64
import java.util.UUID

/**
 * 회원가입, 로그인, 토큰 갱신, 로그아웃, 계정 찾기/비밀번호 재설정을 담당하는 인증 서비스.
 */
@Service
@Transactional
class AuthService(
    private val userRepository: UserRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val passwordResetTokenRepository: PasswordResetTokenRepository,
    private val passwordResetSender: PasswordResetSender,
    private val passwordEncoder: PasswordEncoder,
    private val jwtTokenProvider: JwtTokenProvider,
    private val jwtProperties: JwtProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val secureRandom = SecureRandom()

    companion object {
        /** 재설정 링크 유효 시간(분). 메일함에 남아도 곧 무효가 되도록 짧게 잡는다. */
        const val RESET_TOKEN_TTL_MINUTES = 30L
    }

    /**
     * 회원가입. 이메일/닉네임 중복 확인 후 계정을 생성하고 토큰을 발급합니다.
     * nickname 미입력 시 이메일 @ 앞부분을 기본값으로 사용합니다.
     *
     * 필수 약관 동의 여부는 [SignupRequest]의 `@AssertTrue`로 검증되므로 여기까지 오면 동의된 상태다.
     * 동의 시각을 기록해 두어 나중에 "언제 동의했는지" 증빙할 수 있게 한다.
     *
     * @param request 이메일, 비밀번호, 닉네임(선택), 이름, 전화번호, 약관 동의
     * @return Access/Refresh 토큰 쌍
     * @throws BusinessException 이메일/닉네임 중복 시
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
        val now = OffsetDateTime.now()
        val user = userRepository.save(
            User(
                email = request.email,
                passwordHash = passwordEncoder.encode(request.password)!!,
                nickname = nickname,
                name = request.name,
                phone = request.phone,
                termsAgreedAt = now,
                privacyAgreedAt = now,
                // 선택 약관은 동의한 경우에만 시각을 남긴다. 미동의는 null.
                marketingAgreedAt = now.takeIf { request.agreeMarketing },
            ),
        )
        return issueTokens(user)
    }

    /**
     * 이메일 사용 가능 여부. (회원가입 화면 실시간 중복 확인용)
     *
     * 이 엔드포인트는 "해당 이메일의 가입 여부"를 알려주므로 계정 존재 여부가 노출된다.
     * 회원가입 UX상 불가피한 노출이며(가입 시도해도 어차피 알 수 있음), 대신 브루트포스로
     * 이메일 목록을 수집하지 못하도록 rate limit 을 거는 것을 전제로 한다.
     */
    @Transactional(readOnly = true)
    fun isEmailAvailable(email: String): Boolean = !userRepository.existsByEmail(email)

    /** 닉네임 사용 가능 여부. (회원가입 화면 실시간 중복 확인용) */
    @Transactional(readOnly = true)
    fun isNicknameAvailable(nickname: String): Boolean = !userRepository.existsByNicknameActive(nickname)

    /**
     * 아이디(이메일) 찾기. 이름 + 전화번호가 일치하는 활성 계정의 이메일을 마스킹해 반환합니다.
     *
     * 전체 이메일을 그대로 주면 이름+전화번호만 아는 제3자가 타인의 이메일을 획득할 수 있으므로
     * 마스킹해서 "본인이 자기 계정을 알아볼 수 있는" 수준까지만 노출한다.
     *
     * @return 마스킹된 이메일 목록 (일치 계정이 없으면 빈 목록)
     */
    @Transactional(readOnly = true)
    fun findEmailsByNameAndPhone(name: String, phone: String): List<String> =
        userRepository.findAllByNameAndPhoneActive(name, phone)
            .map { maskEmail(it.email) }

    /**
     * 이메일 마스킹. 로컬파트 앞 2글자만 남기고 나머지를 * 로 가린다.
     * 예) `demo@nook.com` → `de**@nook.com`, `ab@x.com` → `ab@x.com`, `a@x.com` → `a*@x.com`
     */
    private fun maskEmail(email: String): String {
        val local = email.substringBefore("@")
        val domain = email.substringAfter("@")
        val masked = when {
            local.length <= 2 -> local.padEnd(2, '*')
            else -> local.take(2) + "*".repeat(local.length - 2)
        }
        return "$masked@$domain"
    }

    /**
     * 로그인. 이메일·비밀번호를 검증하고 토큰을 발급합니다.
     * 소프트 삭제된 계정은 로그인이 거부됩니다.
     *
     * @param request 이메일, 비밀번호
     * @return Access/Refresh 토큰 쌍
     * @throws BusinessException 자격증명 불일치, 삭제된 계정, 또는 정지된 계정(ACCOUNT_SUSPENDED)
     */
    fun login(request: LoginRequest): TokenResponse {
        val user = userRepository.findByEmailAndIsDeletedFalse(request.email)
            ?: throw BusinessException("INVALID_CREDENTIALS", "이메일 또는 비밀번호가 올바르지 않습니다.", HttpStatus.UNAUTHORIZED)
        if (!passwordEncoder.matches(request.password, user.passwordHash)) {
            throw BusinessException("INVALID_CREDENTIALS", "이메일 또는 비밀번호가 올바르지 않습니다.", HttpStatus.UNAUTHORIZED)
        }
        if (!user.isActive) {
            throw BusinessException("ACCOUNT_SUSPENDED", "정지된 계정입니다. 관리자에게 문의하세요.", HttpStatus.FORBIDDEN)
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
        if (!stored.user.isActive) {
            throw BusinessException("ACCOUNT_SUSPENDED", "정지된 계정입니다. 관리자에게 문의하세요.", HttpStatus.FORBIDDEN)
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
     * 비밀번호 재설정 요청. 해당 이메일 계정이 있으면 1회용 토큰을 발급합니다.
     *
     * **계정 존재 여부를 노출하지 않는다** — 가입되지 않은 이메일이어도 정상 응답한다.
     * 여기서 404를 주면 이 엔드포인트가 "가입 여부 조회기"로 악용된다.
     *
     * 토큰 원문은 반환하지 않고 발송 경로(메일)로만 전달한다. API 응답에 토큰을 담으면
     * 이메일 소유 확인이라는 절차 자체가 무의미해진다.
     *
     * @param email 재설정할 계정 이메일
     */
    fun requestPasswordReset(email: String) {
        val user = userRepository.findByEmailAndIsDeletedFalse(email)
        if (user == null) {
            // 존재하지 않는 계정 — 아무 것도 하지 않고 조용히 종료한다(응답은 성공).
            log.info("비밀번호 재설정 요청 — 미가입 이메일이라 무시함")
            return
        }
        issuePasswordResetLink(user)
    }

    /**
     * 해당 사용자에게 재설정 링크를 새로 발급해 발송 경로(메일)로 전달한다.
     * 이전에 발급된 미사용 링크는 즉시 무효화된다.
     *
     * 관리자의 강제 초기화([com.neulbom.nook.api.domain.admin.AdminUserService.resetPassword])도
     * 이 경로를 그대로 쓴다 — 토큰 원문이 API 응답이나 관리자 화면으로 새어나가지 않게 하기 위해서다.
     *
     * @param user 이미 조회된 대상 사용자
     */
    fun issuePasswordResetLink(user: User) {
        val (email, rawToken) = issueResetToken(user)

        // 커밋 후에 보낸다. 지금 보내면 뒤에서 롤백됐을 때 토큰은 DB 에 없는데 메일은 이미
        // 나간 상태가 된다. 사용자는 링크를 누르고 "만료된 링크입니다"를 보게 되는데,
        // 방금 받은 메일이라 무엇이 잘못됐는지 짐작할 방법이 없다.
        //
        // 발송 실패는 여기서 삼킨다. 이 경로는 로그인 화면의 "비밀번호를 잊으셨나요"라
        // 성공과 실패의 응답이 달라지는 순간 "이 이메일로 가입한 사람이 있는가"를 알려주는
        // 조회기가 된다. 원인은 로그에만 남긴다.
        AfterCommit.execute {
            runCatching { passwordResetSender.send(email, rawToken) }
                .onFailure { log.error("재설정 메일 발송 실패(공개 경로 — 응답은 성공으로 유지). to={}", email, it) }
        }
    }

    /**
     * 재설정 링크를 **지금 발송하고, 실패하면 알린다.** 관리자 강제 초기화 전용.
     *
     * 공개 경로와 다른 점은 딱 하나 — 발송 실패를 삼키지 않는다. 관리자는 대상 계정이
     * 있다는 걸 이미 알고 누른 것이라 숨길 게 없고, 오히려 실패를 모르면 안 된다.
     * "메일 발송 완료"를 보고 그대로 사용자에게 전달하면, 사용자는 오지 않는 메일을
     * 기다리게 되고 아무도 무엇이 잘못됐는지 모른다.
     *
     * 커밋 전에 보내는 것도 의도적이다. 실패가 호출자의 트랜잭션을 되돌려야
     * "받지도 못한 링크의 토큰"이 DB에 남지 않는다. 호출자는 이 호출을 **마지막에** 둬서,
     * 발송 후에 실패할 수 있는 구간을 최대한 줄인다.
     *
     * @throws MailDeliveryException 발송 실패
     */
    fun issuePasswordResetLinkNow(user: User) {
        val (email, rawToken) = issueResetToken(user)
        passwordResetSender.send(email, rawToken)
    }

    /**
     * 토큰을 발급해 저장한다. 이전 미사용 링크는 즉시 무효화된다.
     *
     * @return (수신자 이메일, 토큰 원문). 원문은 여기서만 볼 수 있고 DB에는 해시만 남는다.
     */
    private fun issueResetToken(user: User): Pair<String, String> {
        val now = OffsetDateTime.now()
        // 새 링크를 발급하면 이전 링크는 즉시 무효화한다.
        passwordResetTokenRepository.invalidateAllByUserId(user.id!!, now)

        val rawToken = generateResetToken()
        passwordResetTokenRepository.save(
            PasswordResetToken(
                user = user,
                tokenHash = sha256Hex(rawToken),
                expiresAt = now.plusMinutes(RESET_TOKEN_TTL_MINUTES),
            ),
        )
        return user.email to rawToken
    }

    /**
     * 비밀번호 재설정 수행. 토큰을 검증하고 새 비밀번호로 교체합니다.
     *
     * 성공 시 해당 사용자의 Refresh 토큰을 전부 폐기한다 — 비밀번호가 바뀌었는데
     * 탈취된 세션이 그대로 살아있으면 재설정의 의미가 없다.
     *
     * @param rawToken    메일로 전달된 토큰 원문
     * @param newPassword 새 비밀번호
     * @throws BusinessException 토큰이 없거나 만료/사용됨
     */
    fun resetPassword(rawToken: String, newPassword: String) {
        val token = passwordResetTokenRepository.findByTokenHash(sha256Hex(rawToken))
            ?: throw BusinessException("INVALID_RESET_TOKEN", "링크가 올바르지 않거나 만료되었습니다.", HttpStatus.BAD_REQUEST)
        if (token.isUnusable()) {
            throw BusinessException("INVALID_RESET_TOKEN", "링크가 올바르지 않거나 만료되었습니다.", HttpStatus.BAD_REQUEST)
        }
        val user = token.user
        user.passwordHash = passwordEncoder.encode(newPassword)!!
        token.usedAt = OffsetDateTime.now()
        // 비밀번호 변경 = 기존 세션 전부 무효화
        refreshTokenRepository.deleteAllByUserId(user.id!!)
        log.info("비밀번호 재설정 완료 — userId={}", user.id)
    }

    /**
     * 현재 사용자의 비밀번호가 맞는지 확인한다(민감작업 재인증용).
     * @return 일치하면 true.
     */
    @Transactional(readOnly = true)
    fun verifyPassword(userId: UUID, rawPassword: String): Boolean {
        val user = userRepository.findById(userId)
            .orElseThrow { BusinessException("USER_NOT_FOUND", "사용자를 찾을 수 없습니다.", HttpStatus.NOT_FOUND) }
        return passwordEncoder.matches(rawPassword, user.passwordHash)
    }

    /** 추측 불가능한 재설정 토큰 생성 (256비트 난수, URL-safe). */
    private fun generateResetToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    /** 토큰 원문 → SHA-256 hex. DB에는 이 값만 저장한다. */
    private fun sha256Hex(raw: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray())
            .joinToString("") { "%02x".format(it) }

    /**
     * Access + Refresh 토큰을 발급하고 Refresh 토큰을 DB에 저장합니다.
     *
     * @param user 토큰 발급 대상 사용자
     * @return TokenResponse
     */
    private fun issueTokens(user: User): TokenResponse {
        val userId = user.id!!
        val accessToken = jwtTokenProvider.createAccessToken(userId, user.role)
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
