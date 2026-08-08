package com.neulbom.nook.api.global.filter

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.core.annotation.Order
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.util.concurrent.ConcurrentHashMap

/**
 * IP 기준 슬라이딩 윈도우 Rate Limiting 필터.
 *
 * 예전에는 `/auth/login` 하나만 막았다. 그런데 그 옆에는 무제한으로 두드릴 수 있는
 * 문이 여러 개 있었다:
 *
 * - `check-email` / `check-nickname` — "이 이메일 쓰는 사람 있나요?"를 무한히 물어볼 수 있다.
 *   가입자 명단을 통째로 확인하는 데 쓰인다.
 * - `find-email` / `password/reset-request` — 남의 계정으로 메일을 무한히 보낼 수 있다.
 *   우리 발송 도메인의 평판이 깎이고, 받는 사람은 영문 모를 메일에 시달린다.
 * - `password/reset` — 재설정 토큰을 무한히 찍어볼 수 있다.
 * - `verify-password` — 재인증 화면은 로그인과 똑같은 비밀번호 브루트포스 대상인데,
 *   이미 로그인한 상태라 오히려 로그인보다 조용하다.
 * - `claim` — 등록 코드(8자)를 무한히 대입해 남의 기기를 가져갈 수 있다.
 * - `command` — 급수는 API-3이 따로 막지만 조명 on/off 연타는 남아 있었다.
 *
 * 규칙은 [rules] 한곳에 모여 있다. 엔드포인트를 추가할 때 여기만 보면 된다.
 *
 * 외부 의존성 없이 ConcurrentHashMap + 슬라이딩 윈도우로 구현한다.
 * 단일 인스턴스 배포에 적합하다(멀티 인스턴스로 가면 Redis 기반으로 옮겨야 한다 —
 * 인스턴스마다 따로 세면 상한이 인스턴스 수만큼 곱해진다).
 */
@Component
@Order(Int.MIN_VALUE + 1) // TraceIdFilter(HIGHEST_PRECEDENCE) 다음 — 429 응답도 traceId 로그에 포함되도록
@ConditionalOnProperty(name = ["rate-limit.enabled"], havingValue = "true", matchIfMissing = true)
class RateLimitFilter(
    @Value("\${rate-limit.login.capacity:5}") private val loginCapacity: Int,
    @Value("\${rate-limit.login.refill-minutes:15}") private val loginWindowMinutes: Long,

    /**
     * 우리 앞에 있는 **신뢰할 수 있는** 프록시 홉 수.
     *
     * 지금 구성은 Caddy 하나뿐이라 1이다. 이 값이 왜 필요한지는 [resolveClientIp] 참고.
     */
    @Value("\${rate-limit.trusted-proxy-count:1}") private val trustedProxyCount: Int,
) : OncePerRequestFilter() {

    private val log = LoggerFactory.getLogger(javaClass)

    /**
     * "규칙이름|IP" → 윈도우 안의 시도 시각 목록.
     *
     * 규칙마다 통을 나눈다. 한 통에 섞으면 이메일 중복확인 몇 번에 로그인이 막힌다.
     */
    private val attempts = ConcurrentHashMap<String, MutableList<Long>>()

    /** `/api/v1/devices/{uuid}/command` */
    private val commandPathPattern = Regex("^/api/v1/devices/[^/]+/command$")

    private val rules: List<Rule> by lazy {
        listOf(
            // 비밀번호를 맞히려는 시도들 — 기존 로그인 설정값을 그대로 쓴다.
            Rule("login", "POST", loginCapacity, loginWindowMinutes) { it == "/api/v1/auth/login" },
            Rule("verify-password", "POST", loginCapacity, loginWindowMinutes) {
                it == "/api/v1/auth/verify-password"
            },

            // 메일을 발송시키는 경로 — 남의 주소로 메일을 쏘는 데 쓰인다. 짜게 잡는다.
            Rule("find-email", "POST", 5, 15) { it == "/api/v1/auth/find-email" },
            Rule("reset-request", "POST", 5, 15) { it == "/api/v1/auth/password/reset-request" },

            // 토큰·코드 대입
            Rule("password-reset", "POST", 10, 15) { it == "/api/v1/auth/password/reset" },
            Rule("claim", "POST", 10, 15) { it == "/api/v1/devices/claim" },

            // 계정 존재 확인(열거). 가입 화면이 입력 중에 물어보므로 오타 수정까지 감안해
            // 넉넉히 준다. 그래도 명단을 훑기에는 턱없이 느리다.
            Rule("availability", "GET", 40, 15) {
                it == "/api/v1/auth/check-email" || it == "/api/v1/auth/check-nickname"
            },

            // 기기 명령. 급수 상한은 API-3이 따로 보지만 조명 연타는 여기서 막는다.
            Rule("command", "POST", 60, 15) { commandPathPattern.matches(it) },
        )
    }

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val rule = rules.firstOrNull { it.method == request.method && it.matchesPath(request.requestURI) }
        if (rule != null) {
            val ip = resolveClientIp(request)
            if (isRateLimited("${rule.name}|$ip", rule.capacity, rule.windowMinutes * 60_000L)) {
                log.info("레이트리밋 초과 — rule={}, ip={}", rule.name, ip)
                writeTooManyRequests(response, rule)
                return
            }
        }
        chain.doFilter(request, response)
    }

    /**
     * 슬라이딩 윈도우 판정 + 기록.
     *
     * 판정과 기록을 [ConcurrentHashMap.compute] 안에서 한다. 예전처럼 `computeIfAbsent`로
     * 리스트를 꺼내 놓고 밖에서 잠그면, 그 사이 청소 작업이 그 키를 지워버릴 수 있다
     * (지워진 리스트에 기록하면 그 시도는 세어지지 않는다). compute 안에서는 같은 키에 대해
     * 다른 연산이 못 들어오므로 그 틈이 없다.
     *
     * @return 허용 초과 여부 (true = 429)
     */
    private fun isRateLimited(key: String, capacity: Int, windowMs: Long): Boolean {
        val now = System.currentTimeMillis()
        var limited = false
        attempts.compute(key) { _, existing ->
            val hits = existing ?: ArrayList()
            hits.removeIf { it < now - windowMs }
            if (hits.size >= capacity) limited = true else hits.add(now)
            hits
        }
        return limited
    }

    /**
     * 만료된 기록을 치운다.
     *
     * 이게 없으면 `attempts` 는 **한 번이라도 요청한 모든 IP**를 영원히 들고 있는다.
     * 로그인 한 번 실패한 IP도, 3개월 전에 스캔하고 간 봇도 계속 남는다. 서버를 재시작하기
     * 전까지 줄어들 일이 없으니 이건 그냥 메모리 누수다.
     *
     * 비어 있는 통은 키까지 지운다(compute 가 null 을 돌려주면 항목이 사라진다).
     */
    @Scheduled(fixedDelayString = "\${rate-limit.eviction-interval-ms:300000}")
    fun evictExpiredEntries() {
        val longestWindowMs = rules.maxOf { it.windowMinutes } * 60_000L
        val cutoff = System.currentTimeMillis() - longestWindowMs
        val before = attempts.size

        attempts.keys.toList().forEach { key ->
            attempts.computeIfPresent(key) { _, hits ->
                hits.removeIf { it < cutoff }
                if (hits.isEmpty()) null else hits
            }
        }

        val removed = before - attempts.size
        if (removed > 0) log.debug("레이트리밋 기록 정리 — {}개 IP 항목 제거, 잔여 {}개", removed, attempts.size)
    }

    private fun writeTooManyRequests(response: HttpServletResponse, rule: Rule) {
        response.status = 429
        response.contentType = "application/json;charset=UTF-8"
        response.writer.write(
            """{"success":false,"error":{"code":"RATE_LIMIT_EXCEEDED","message":"${rule.messageFor()}"}}""",
        )
    }

    /**
     * 클라이언트 실제 IP.
     *
     * `X-Forwarded-For` 를 **그대로 믿으면 안 된다.** 이 헤더는 요청자가 마음대로 채워
     * 보낼 수 있어서, 매 요청 다른 값을 넣으면 IP 기준 제한이 통째로 무력화된다.
     * 예전 구현은 맨 앞 값을 썼는데, 맨 앞은 바로 그 "요청자가 적어 넣은 값"이다.
     *
     * 프록시는 헤더 **오른쪽에** 자기가 실제로 본 주소를 덧붙인다. 그래서 신뢰할 수 있는
     * 홉이 하나(Caddy)면 마지막 값이 진짜다. 요청자가 `1.2.3.4` 를 위조해 보내도
     * Caddy 를 지나면 `1.2.3.4, <진짜IP>` 가 되고, 우리는 뒤엣것을 본다.
     *
     * 헤더가 없거나 홉 수가 모자라면 소켓 주소로 떨어진다 — 위조할 수 없는 값이다.
     */
    private fun resolveClientIp(request: HttpServletRequest): String {
        val header = request.getHeader("X-Forwarded-For") ?: return request.remoteAddr
        val hops = header.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val index = hops.size - trustedProxyCount
        return if (index in hops.indices) hops[index] else request.remoteAddr
    }

    /**
     * 하나의 제한 규칙.
     *
     * @property name           통을 나누는 이름. 규칙이 다르면 서로 영향을 주지 않는다.
     * @property method         HTTP 메서드
     * @property capacity       윈도우 안 허용 횟수
     * @property windowMinutes  윈도우 길이(분)
     * @property matchesPath    요청 URI 가 이 규칙 대상인지
     */
    private class Rule(
        val name: String,
        val method: String,
        val capacity: Int,
        val windowMinutes: Long,
        val matchesPath: (String) -> Boolean,
    ) {
        /** 사용자에게 보일 문구. 무엇을 하다 막혔는지 알 수 있어야 다시 시도할 수 있다. */
        fun messageFor(): String = when (name) {
            "login", "verify-password" -> "비밀번호 확인 시도가 너무 많습니다. ${windowMinutes}분 후 다시 시도해주세요."
            "find-email", "reset-request" -> "메일 발송 요청이 너무 많습니다. ${windowMinutes}분 후 다시 시도해주세요."
            "claim" -> "등록 코드 입력이 너무 많습니다. ${windowMinutes}분 후 다시 시도해주세요."
            "command" -> "기기 조작 요청이 너무 많습니다. 잠시 후 다시 시도해주세요."
            else -> "요청이 너무 많습니다. ${windowMinutes}분 후 다시 시도해주세요."
        }
    }
}
