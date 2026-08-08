package com.neulbom.nook.api.domain.auth

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.stereotype.Component

/**
 * 비밀번호 재설정 링크 전달 수단.
 *
 * 현재 프로젝트에는 메일 발송 인프라(SMTP)가 없다. 나중에 `spring-boot-starter-mail` 기반
 * 구현체를 추가하고 이 인터페이스만 갈아끼우면 되도록 분리해 둔다.
 */
interface PasswordResetSender {
    /**
     * 재설정 링크를 사용자에게 전달한다.
     *
     * **실패하면 [MailDeliveryException]을 던진다.** 삼킬지 말지는 호출자가 정한다 —
     * 공개 재설정 요청은 계정 존재를 노출하지 않으려고 삼키고, 관리자 강제 초기화는
     * 알아야 하므로 그대로 올린다. 이 계층에서 미리 삼켜 버리면 관리자 경로에서
     * 되살릴 방법이 없다.
     *
     * @param email    수신자 이메일
     * @param rawToken 토큰 원문 (DB에는 해시만 저장되므로 이 값은 여기서만 볼 수 있다)
     */
    fun send(email: String, rawToken: String)
}

/**
 * 테스트베드용 임시 구현 — 재설정 링크를 로그로만 출력한다.
 *
 * ⚠️ 운영에서는 절대 사용하면 안 된다. 서버 로그에 접근할 수 있는 사람이
 * 누구의 비밀번호든 재설정할 수 있게 되기 때문이다.
 * SMTP 구현체를 추가하면 `@ConditionalOnMissingBean` 에 의해 이 빈은 자동으로 물러난다.
 */
@Component
@ConditionalOnMissingBean(name = ["smtpPasswordResetSender"])
class LoggingPasswordResetSender(
    @Value("\${app.password-reset.base-url:http://localhost:5173/reset-password}")
    private val baseUrl: String,
) : PasswordResetSender {

    private val log = LoggerFactory.getLogger(javaClass)

    override fun send(email: String, rawToken: String) {
        log.warn(
            "[임시] 메일 발송 인프라가 없어 재설정 링크를 로그로 출력합니다. " +
                "수신자={} 링크={}?token={}",
            email,
            baseUrl,
            rawToken,
        )
    }
}
