package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.global.exception.BusinessException
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.security.MessageDigest

/**
 * EMQX 브로커가 MQTT CONNECT 인증을 위임하는 내부 엔드포인트.
 * 유저(JWT) 인증이 아니라 공유 시크릿(X-Internal-Token)으로 EMQX만 호출하게 막는다.
 * 응답은 EMQX HTTP authenticator 규약: {"result":"allow"|"deny"}.
 */
@RestController
@RequestMapping("/internal/mqtt")
class InternalMqttAuthController(
    private val deviceRepository: DeviceRepository,
    @Value("\${internal.mqtt-token:}") private val internalToken: String,

    /**
     * nook-api 자신이 브로커에 접속할 때 쓰는 계정.
     *
     * 이 계정도 여기서 인증한다. 예전에는 EMQX 대시보드의 Built-in Database 에 사람이
     * 손으로 등록해야 했는데(런북 4번), 그건 레포에 남지 않는 설정이라 서버를 새로 세우면
     * 아무도 기억하지 못한다. 게다가 그 단계를 빠뜨린 채 익명 접속만 차단하면 백엔드
     * 자신의 구독이 끊겨 센서 수신이 통째로 멈춘다.
     *
     * 여기서 처리하면 EMQX 쪽에는 HTTP 인증 소스 하나만 있으면 된다.
     */
    @Value("\${mqtt.username:}") private val backendUsername: String,
    @Value("\${mqtt.password:}") private val backendPassword: String,
) {
    /**
     * 두 종류의 접속을 인증한다.
     *
     * 1. **기기** — `username = device.id`, `password = device_key`. 활성 기기여야 한다.
     * 2. **nook-api 자신** — `mqtt.username` / `mqtt.password` 와 일치.
     *
     * @throws BusinessException 내부 토큰 불일치(401)
     */
    @PostMapping("/auth")
    fun auth(
        @RequestHeader(value = "X-Internal-Token", required = false) token: String?,
        @RequestBody req: MqttAuthRequest,
    ): MqttAuthResponse {
        // 상수시간 비교 — 길이·내용에 따라 응답 시간이 달라지면 토큰을 한 글자씩 맞춰 볼 수 있다.
        if (internalToken.isBlank() || !constantTimeEquals(token, internalToken)) {
            throw BusinessException("INTERNAL_TOKEN_MISMATCH", "내부 토큰 불일치", HttpStatus.UNAUTHORIZED)
        }
        return MqttAuthResponse(if (isBackend(req) || isActiveDevice(req)) "allow" else "deny")
    }

    /** nook-api 자신의 접속인지. 계정이 설정돼 있지 않으면(빈 값) 이 경로는 아예 열리지 않는다. */
    private fun isBackend(req: MqttAuthRequest): Boolean =
        backendUsername.isNotBlank() &&
            req.username == backendUsername &&
            constantTimeEquals(req.password, backendPassword)

    /** device_key 로 찾은 활성 기기이고, username 이 그 기기의 id 와 같은지. */
    private fun isActiveDevice(req: MqttAuthRequest): Boolean {
        val device = deviceRepository.findByDeviceKey(req.password.orEmpty()) ?: return false
        return device.isActive && device.id.toString() == req.username
    }

    private fun constantTimeEquals(a: String?, b: String): Boolean =
        MessageDigest.isEqual(a.orEmpty().toByteArray(), b.toByteArray())
}

/** EMQX가 보내는 인증 요청. clientid/username/password는 EMQX authn placeholder 매핑. */
data class MqttAuthRequest(val clientid: String?, val username: String?, val password: String?)

/** EMQX HTTP authenticator 규약 응답. */
data class MqttAuthResponse(val result: String)
