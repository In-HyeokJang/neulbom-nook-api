package com.neulbom.nook.api.global.filter

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse

/**
 * LoginRateLimitFilter 단위 테스트.
 * IP 기준 Rate Limit 로직과 429 응답을 검증합니다.
 */
class LoginRateLimitFilterTest {

    private lateinit var filter: LoginRateLimitFilter

    @BeforeEach
    fun setUp() {
        // capacity=2, refill=15min 으로 빠르게 한계 도달
        filter = LoginRateLimitFilter(capacity = 2, refillMinutes = 15L)
    }

    @Test
    fun `login requests within capacity are allowed`() {
        repeat(2) {
            val (req, res) = loginRequest("1.2.3.4")
            filter.doFilter(req, res) { _, _ -> }
            assertEquals(200, res.status, "시도 ${it + 1}번째는 허용되어야 함")
        }
    }

    @Test
    fun `login request exceeding capacity returns 429`() {
        // given — 버킷 소진
        repeat(2) {
            val (req, res) = loginRequest("2.3.4.5")
            filter.doFilter(req, res) { _, _ -> }
        }

        // when — 초과 요청
        val (req, res) = loginRequest("2.3.4.5")
        filter.doFilter(req, res) { _, _ -> }

        // then
        assertEquals(429, res.status)
        assert(res.contentAsString.contains("RATE_LIMIT_EXCEEDED"))
    }

    @Test
    fun `different IPs have independent buckets`() {
        // given — IP-A 버킷 소진
        repeat(2) {
            val (req, res) = loginRequest("10.0.0.1")
            filter.doFilter(req, res) { _, _ -> }
        }

        // when — IP-B는 아직 제한되지 않음
        val (req, res) = loginRequest("10.0.0.2")
        filter.doFilter(req, res) { _, _ -> }

        // then
        assertEquals(200, res.status)
    }

    @Test
    fun `non-login endpoints are not rate limited`() {
        val req = MockHttpServletRequest("POST", "/api/v1/auth/signup")
        req.remoteAddr = "3.4.5.6"
        val res = MockHttpServletResponse()

        // signup 엔드포인트는 rate limit 대상이 아님
        repeat(10) {
            filter.doFilter(MockHttpServletRequest("POST", "/api/v1/auth/signup").also { it.remoteAddr = "3.4.5.6" }, res) { _, _ -> }
        }

        assertEquals(200, res.status)
    }

    @Test
    fun `X-Forwarded-For header is used for IP resolution`() {
        // given — X-Forwarded-For 헤더로 실제 IP 전달 (Caddy 리버스 프록시 환경)
        repeat(2) {
            val (req, res) = loginRequest("127.0.0.1", forwardedFor = "192.168.1.100")
            filter.doFilter(req, res) { _, _ -> }
        }

        val (req, res) = loginRequest("127.0.0.1", forwardedFor = "192.168.1.100")
        filter.doFilter(req, res) { _, _ -> }

        assertEquals(429, res.status)
    }

    private fun loginRequest(
        remoteAddr: String,
        forwardedFor: String? = null,
    ): Pair<MockHttpServletRequest, MockHttpServletResponse> {
        val req = MockHttpServletRequest("POST", "/api/v1/auth/login")
        req.remoteAddr = remoteAddr
        forwardedFor?.let { req.addHeader("X-Forwarded-For", it) }
        return req to MockHttpServletResponse()
    }
}
