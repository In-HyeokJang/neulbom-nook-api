package com.neulbom.nook.api.global.filter

import com.neulbom.nook.api.global.web.ClientIpResolver
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse

/**
 * RateLimitFilter 단위 테스트.
 *
 * 확인하는 것: 규칙별로 통이 나뉘는지, IP별로 나뉘는지, 위조된 X-Forwarded-For 로
 * 제한을 빠져나갈 수 없는지, 그리고 만료된 기록이 실제로 치워지는지.
 */
class RateLimitFilterTest {

    private lateinit var filter: RateLimitFilter

    @BeforeEach
    fun setUp() {
        // login 계열은 capacity=2 로 빠르게 한계에 도달시킨다. 나머지 규칙 상한은 코드 상수.
        filter = RateLimitFilter(
            loginCapacity = 2,
            loginWindowMinutes = 15L,
            clientIpResolver = ClientIpResolver(trustedProxyCount = 1),
        )
    }

    private fun request(
        method: String,
        uri: String,
        remoteAddr: String,
        forwardedFor: String? = null,
    ): Pair<MockHttpServletRequest, MockHttpServletResponse> {
        val req = MockHttpServletRequest(method, uri)
        req.remoteAddr = remoteAddr
        forwardedFor?.let { req.addHeader("X-Forwarded-For", it) }
        return req to MockHttpServletResponse()
    }

    private fun send(
        method: String,
        uri: String,
        remoteAddr: String,
        forwardedFor: String? = null,
    ): MockHttpServletResponse {
        val (req, res) = request(method, uri, remoteAddr, forwardedFor)
        filter.doFilter(req, res) { _, _ -> }
        return res
    }

    // ── 기본 동작 ─────────────────────────────────────────────────────────

    @Test
    fun `상한 안의 로그인 시도는 통과한다`() {
        repeat(2) {
            assertEquals(200, send("POST", "/api/v1/auth/login", "1.2.3.4").status, "${it + 1}번째")
        }
    }

    @Test
    fun `상한을 넘긴 로그인 시도는 429`() {
        repeat(2) { send("POST", "/api/v1/auth/login", "2.3.4.5") }

        val res = send("POST", "/api/v1/auth/login", "2.3.4.5")

        assertEquals(429, res.status)
        assertTrue(res.contentAsString.contains("RATE_LIMIT_EXCEEDED"))
    }

    @Test
    fun `IP 가 다르면 서로 영향을 주지 않는다`() {
        repeat(2) { send("POST", "/api/v1/auth/login", "10.0.0.1") }

        assertEquals(200, send("POST", "/api/v1/auth/login", "10.0.0.2").status)
    }

    @Test
    fun `제한 대상이 아닌 엔드포인트는 그냥 통과한다`() {
        // 가입은 규칙 목록에 없다
        repeat(10) {
            assertEquals(200, send("POST", "/api/v1/auth/signup", "3.4.5.6").status)
        }
    }

    // ── 규칙 분리 ─────────────────────────────────────────────────────────

    @Test
    fun `규칙이 다르면 통이 따로다 — 이메일 확인 때문에 로그인이 막히지 않는다`() {
        // 가입 화면에서 중복확인을 여러 번 두드린 상황
        repeat(5) { send("GET", "/api/v1/auth/check-email", "9.9.9.9") }

        assertEquals(200, send("POST", "/api/v1/auth/login", "9.9.9.9").status)
    }

    @Test
    fun `verify-password 도 로그인과 같은 상한으로 막힌다`() {
        // 재인증 화면은 이미 로그인한 상태라 더 조용한 브루트포스 대상이다
        repeat(2) { send("POST", "/api/v1/auth/verify-password", "8.8.8.8") }

        assertEquals(429, send("POST", "/api/v1/auth/verify-password", "8.8.8.8").status)
    }

    @Test
    fun `메일 발송 경로도 제한된다`() {
        repeat(5) { send("POST", "/api/v1/auth/password/reset-request", "7.7.7.7") }

        assertEquals(429, send("POST", "/api/v1/auth/password/reset-request", "7.7.7.7").status)
    }

    @Test
    fun `claim 코드 대입도 제한된다`() {
        repeat(10) { send("POST", "/api/v1/devices/claim", "6.6.6.6") }

        assertEquals(429, send("POST", "/api/v1/devices/claim", "6.6.6.6").status)
    }

    @Test
    fun `기기 명령 경로는 기기 id 가 달라도 같은 통을 쓴다`() {
        // 규칙은 IP 기준이다 — 기기를 바꿔 가며 두드려도 빠져나갈 수 없어야 한다
        repeat(60) { send("POST", "/api/v1/devices/$it-device/command", "5.5.5.5") }

        assertEquals(429, send("POST", "/api/v1/devices/other/command", "5.5.5.5").status)
    }

    // ── X-Forwarded-For ───────────────────────────────────────────────────

    @Test
    fun `프록시가 붙여 준 마지막 값을 실제 IP로 쓴다`() {
        // Caddy 뒤: XFF 에는 클라이언트 주소만 있고 그게 마지막 값이다
        repeat(2) { send("POST", "/api/v1/auth/login", "127.0.0.1", forwardedFor = "192.168.1.100") }

        assertEquals(429, send("POST", "/api/v1/auth/login", "127.0.0.1", forwardedFor = "192.168.1.100").status)
    }

    @Test
    fun `X-Forwarded-For 를 위조해도 제한을 빠져나갈 수 없다`() {
        // 공격자가 매 요청 다른 값을 앞에 적어 보낸다. 프록시는 그 오른쪽에 진짜 주소를
        // 덧붙이므로, 마지막 값을 보는 한 전부 같은 통으로 들어간다.
        repeat(2) {
            send("POST", "/api/v1/auth/login", "127.0.0.1", forwardedFor = "$it.$it.$it.$it, 203.0.113.9")
        }

        val res = send("POST", "/api/v1/auth/login", "127.0.0.1", forwardedFor = "99.99.99.99, 203.0.113.9")

        assertEquals(429, res.status, "위조된 앞자리 값이 아니라 프록시가 붙인 뒷자리를 봐야 한다")
    }

    @Test
    fun `헤더가 없으면 소켓 주소로 떨어진다`() {
        repeat(2) { send("POST", "/api/v1/auth/login", "198.51.100.7") }

        assertEquals(429, send("POST", "/api/v1/auth/login", "198.51.100.7").status)
    }

    // ── 누수 ──────────────────────────────────────────────────────────────

    @Test
    fun `만료된 기록은 정리되어 IP 항목이 남지 않는다`() {
        // 창이 15분이라 방금 넣은 기록은 안 지워진다. 시간을 돌릴 수는 없으니
        // 정리 대상이 되는 조건(창을 벗어난 기록)을 리플렉션으로 직접 만든다.
        send("POST", "/api/v1/auth/login", "172.16.0.1")

        val field = RateLimitFilter::class.java.getDeclaredField("attempts")
        field.isAccessible = true

        @Suppress("UNCHECKED_CAST")
        val attempts = field.get(filter) as MutableMap<String, MutableList<Long>>
        assertEquals(1, attempts.size, "요청했으므로 항목이 하나 생겨 있어야 한다")

        // 16분 전 기록으로 바꿔 놓는다 — 가장 긴 창(15분)을 벗어난 값
        attempts.values.forEach { hits ->
            hits.clear()
            hits.add(System.currentTimeMillis() - 16 * 60_000L)
        }

        filter.evictExpiredEntries()

        assertEquals(0, attempts.size, "만료된 통은 키까지 사라져야 한다 — 안 그러면 IP가 영원히 쌓인다")
    }
}
