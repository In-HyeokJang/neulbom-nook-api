package com.neulbom.nook.api.domain.auth

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.mail.javamail.MimeMessageHelper
import org.springframework.stereotype.Component

/**
 * SMTP 기반 비밀번호 재설정 메일 발송.
 *
 * `app.mail.enabled=true` 일 때만 빈으로 등록되며, 이 빈 이름("smtpPasswordResetSender")이 존재하면
 * [LoggingPasswordResetSender](`@ConditionalOnMissingBean`)가 자동으로 물러난다.
 *
 * SMTP 제공자 무관 — `spring.mail.host/username/password` 환경변수만 바꾸면 Gmail↔SES/Resend 전환 가능.
 * 지금은 Gmail SMTP(무료)로 발송하며, From은 인증 계정(gmail) + 표시이름(`app.mail.from-name`).
 */
@Component("smtpPasswordResetSender")
@ConditionalOnProperty(name = ["app.mail.enabled"], havingValue = "true")
class SmtpPasswordResetSender(
    private val mailSender: JavaMailSender,
    @Value("\${spring.mail.username:}") private val fromAddress: String,
    @Value("\${app.mail.from-name:Nook}") private val fromName: String,
    @Value("\${app.password-reset.base-url:http://localhost:5173/reset-password}") private val baseUrl: String,
) : PasswordResetSender {

    private val log = LoggerFactory.getLogger(javaClass)

    /**
     * 실패하면 [MailDeliveryException]을 던진다.
     *
     * 예전에는 여기서 삼켰다. 그래야 공개 재설정 요청이 계정 존재를 노출하지 않기 때문인데,
     * 그 이유가 **관리자 강제 초기화에는 해당하지 않는다.** 관리자는 대상 계정이 있다는 걸
     * 이미 알고 누른 것이고, 숨길 것이 없다. 그런데 실패를 삼키니 관리자 화면에는
     * "메일 발송 완료"가 뜨고, 관리자는 그 말을 사용자에게 전달하고, 사용자는 오지 않는
     * 메일을 기다린다. 아무도 무엇이 잘못됐는지 모른다.
     *
     * 삼킬지 말지는 **호출자가** 정한다 — 공개 경로는 삼키고(`AuthService`), 관리자 경로는
     * 그대로 올린다. 발송 계층은 사실만 말한다.
     */
    override fun send(email: String, rawToken: String) {
        val link = "$baseUrl?token=$rawToken"
        try {
            val message = mailSender.createMimeMessage()
            MimeMessageHelper(message, "UTF-8").apply {
                setFrom(fromAddress, fromName) // From = 인증 gmail 주소, 표시이름 = Nook
                setTo(email)
                setSubject("[Nook] 비밀번호 재설정 안내")
                setText(buildHtml(link), true)
            }
            mailSender.send(message)
            log.info("비밀번호 재설정 메일 발송 완료. to={}", email)
        } catch (e: Exception) {
            log.error("비밀번호 재설정 메일 발송 실패. to={}", email, e)
            throw MailDeliveryException(email, e)
        }
    }

    /** 재설정 메일 HTML 본문. 이메일 클라이언트는 외부 CSS를 걷어내므로 인라인 스타일로 작성한다(앱 UI 규칙과 별개). */
    private fun buildHtml(link: String): String =
        """
        <div style="font-family: Apple SD Gothic Neo, Malgun Gothic, sans-serif; color: #111827; line-height: 1.6;">
          <h2 style="color: #15803D; margin: 0 0 16px;">비밀번호 재설정</h2>
          <p>아래 버튼을 눌러 비밀번호를 재설정하세요. 이 링크는 <b>30분 후 만료</b>됩니다.</p>
          <p style="margin: 24px 0;">
            <a href="$link" style="background: #16A34A; color: #ffffff; text-decoration: none; padding: 12px 20px; border-radius: 10px; font-weight: 700; display: inline-block;">비밀번호 재설정하기</a>
          </p>
          <p style="font-size: 14px; color: #6B7280;">버튼이 눌리지 않으면 아래 주소를 복사해 브라우저에 붙여넣으세요.</p>
          <p style="font-size: 13px; color: #6B7280; word-break: break-all;">$link</p>
          <hr style="border: none; border-top: 1px solid #E5E7EB; margin: 24px 0;">
          <p style="font-size: 13px; color: #9CA3AF;">본인이 요청하지 않았다면 이 메일을 무시하세요. 이 메일은 발신 전용이라 회신되지 않습니다.</p>
        </div>
        """.trimIndent()
}
