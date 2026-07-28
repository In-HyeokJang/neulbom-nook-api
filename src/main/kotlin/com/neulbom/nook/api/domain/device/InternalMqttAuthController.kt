package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.global.exception.BusinessException
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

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
) {
    /**
     * device_key(=password)로 활성 기기를 찾고, username(=device.id)이 일치하면 allow.
     *
     * @throws BusinessException 내부 토큰 불일치(401)
     */
    @PostMapping("/auth")
    fun auth(
        @RequestHeader(value = "X-Internal-Token", required = false) token: String?,
        @RequestBody req: MqttAuthRequest,
    ): MqttAuthResponse {
        if (internalToken.isBlank() || token != internalToken) {
            throw BusinessException("INTERNAL_TOKEN_MISMATCH", "내부 토큰 불일치", HttpStatus.UNAUTHORIZED)
        }
        val device = deviceRepository.findByDeviceKey(req.password.orEmpty())
        val ok = device != null && device.isActive && device.id.toString() == req.username
        return MqttAuthResponse(if (ok) "allow" else "deny")
    }
}

/** EMQX가 보내는 인증 요청. clientid/username/password는 EMQX authn placeholder 매핑. */
data class MqttAuthRequest(val clientid: String?, val username: String?, val password: String?)

/** EMQX HTTP authenticator 규약 응답. */
data class MqttAuthResponse(val result: String)
