package com.neulbom.nook.api.global.jwt

import com.neulbom.nook.api.domain.user.UserRepository
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

/**
 * Bearer 토큰을 검증하고 SecurityContext에 인증을 세팅하는 필터.
 *
 * ## 왜 토큰만 믿지 않고 DB를 보는가
 *
 * 예전에는 토큰 서명만 확인하고 토큰 안의 `role` claim 을 그대로 권한으로 썼다. 그러면
 * 관리자가 계정을 정지시켜도, 강등시켜도, 이미 발급된 액세스 토큰이 만료될 때까지
 * (운영 기본값 30분) 아무 일도 일어나지 않는다. 그 30분 동안 정지된 사용자는 기기에
 * 계속 급수 명령을 보낼 수 있었다. "정지"라는 말이 뜻하는 바와 다르다.
 *
 * 그래서 요청마다 사용자 상태를 다시 읽는다. 비용은 PK 조회 한 번이다. 이 서비스의 트래픽
 * 규모(가정용 화분 수십 대)에서 그건 문제가 되지 않고, 정지가 30분 늦게 먹히는 쪽이
 * 훨씬 비싸다. 트래픽이 커지면 짧은 TTL 캐시를 붙이면 되지만, 그 전에는 넣지 않는다 —
 * 캐시는 곧 "정지가 TTL 만큼 늦게 먹힌다"는 뜻이라 지금 고치는 문제를 되돌리는 것이다.
 *
 * 권한도 DB의 `role` 을 쓴다. 토큰 claim 을 쓰면 강등이 같은 이유로 늦게 반영된다.
 *
 * 상태가 맞지 않으면 인증을 세팅하지 않고 넘긴다. 결과적으로 401이 나가고, 웹은 그걸 받아
 * 토큰 갱신을 시도하다가 refresh 도 거부당해(AuthService가 `isActive` 를 본다) 로그아웃된다.
 */
@Component
class JwtAuthenticationFilter(
    private val jwtTokenProvider: JwtTokenProvider,
    private val userRepository: UserRepository,
) : OncePerRequestFilter() {

    private val log = LoggerFactory.getLogger(javaClass)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val token = extractToken(request)
        if (token != null && jwtTokenProvider.validate(token)) {
            val userId = jwtTokenProvider.getUserId(token)
            val user = userRepository.findById(userId).orElse(null)

            when {
                user == null ->
                    log.debug("토큰은 유효하지만 사용자가 없음 — 인증 생략. userId={}", userId)

                user.isDeleted ->
                    log.debug("탈퇴한 사용자의 토큰 — 인증 생략. userId={}", userId)

                !user.isActive ->
                    // 정지는 즉시 먹혀야 한다. 이 로그가 남는다는 건 정지된 계정이 아직
                    // 살아 있는 토큰을 들고 왔다는 뜻이고, 여기서 막히는 게 정상 동작이다.
                    log.info("정지된 계정의 요청 — 인증 생략. userId={}", userId)

                else -> {
                    // 토큰의 role claim 이 아니라 DB의 현재 role 을 쓴다 — 강등 즉시 반영
                    val auth = UsernamePasswordAuthenticationToken(
                        userId.toString(),
                        null,
                        listOf(SimpleGrantedAuthority("ROLE_${user.role}")),
                    )
                    SecurityContextHolder.getContext().authentication = auth
                }
            }
        }
        chain.doFilter(request, response)
    }

    private fun extractToken(request: HttpServletRequest): String? {
        val header = request.getHeader("Authorization") ?: return null
        return if (header.startsWith("Bearer ")) header.removePrefix("Bearer ") else null
    }
}
