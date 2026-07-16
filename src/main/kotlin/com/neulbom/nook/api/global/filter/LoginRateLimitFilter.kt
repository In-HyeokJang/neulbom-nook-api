package com.neulbom.nook.api.global.filter

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * 로그인 엔드포인트 Rate Limiting 필터 (슬라이딩 윈도우 방식).
 *
 * IP 주소 기준으로 [refillMinutes]분 내 [capacity]회 초과 시
 * 429 Too Many Requests 를 반환합니다.
 *
 * 외부 의존성 없이 ConcurrentHashMap + 슬라이딩 윈도우로 구현.
 * 단일 인스턴스 배포에 적합 (멀티 인스턴스는 Redis 기반으로 확장 필요).
 *
 * 활성화: rate-limit.login.enabled=true (기본값)
 * 비활성화: application-test.yaml 에서 false 로 설정
 */
@Component
@Order(Int.MIN_VALUE + 1) // TraceIdFilter(HIGHEST_PRECEDENCE) 다음 — 429 응답도 traceId 로그에 포함되도록
@ConditionalOnProperty(name = ["rate-limit.login.enabled"], havingValue = "true", matchIfMissing = true)
class LoginRateLimitFilter(
    @Value("\${rate-limit.login.capacity:5}") private val capacity: Int,
    @Value("\${rate-limit.login.refill-minutes:15}") private val refillMinutes: Long,
) : OncePerRequestFilter() {

    /** IP → 시도 시각 목록 (슬라이딩 윈도우) */
    private val attempts = ConcurrentHashMap<String, MutableList<Long>>()

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        if (request.method == "POST" && request.requestURI == "/api/v1/auth/login") {
            val ip = resolveClientIp(request)
            if (isRateLimited(ip)) {
                response.status = 429
                response.contentType = "application/json;charset=UTF-8"
                response.writer.write(
                    """{"success":false,"error":{"code":"RATE_LIMIT_EXCEEDED","message":"로그인 시도가 너무 많습니다. ${refillMinutes}분 후 다시 시도해주세요."}}""",
                )
                return
            }
        }
        chain.doFilter(request, response)
    }

    /**
     * 슬라이딩 윈도우 기준으로 요청 허용 여부를 판단하고 시도를 기록합니다.
     *
     * @param ip 클라이언트 IP
     * @return 허용 초과 여부 (true = 429 반환)
     */
    private fun isRateLimited(ip: String): Boolean {
        val now = System.currentTimeMillis()
        val windowStart = now - (refillMinutes * 60 * 1000L)
        val ipAttempts = attempts.computeIfAbsent(ip) {
            Collections.synchronizedList(mutableListOf())
        }
        synchronized(ipAttempts) {
            ipAttempts.removeIf { it < windowStart }
            if (ipAttempts.size >= capacity) return true
            ipAttempts.add(now)
            return false
        }
    }

    /**
     * Caddy 리버스 프록시를 통한 요청은 X-Forwarded-For 헤더로 실제 IP를 전달합니다.
     *
     * @param request HTTP 요청
     * @return 클라이언트 실제 IP 주소
     */
    private fun resolveClientIp(request: HttpServletRequest): String =
        request.getHeader("X-Forwarded-For")
            ?.split(",")
            ?.first()
            ?.trim()
            ?: request.remoteAddr
}
