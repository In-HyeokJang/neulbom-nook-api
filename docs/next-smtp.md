# 다음 작업 계획 — SMTP (비밀번호 재설정 메일 실발송)

> 작성: 2026-07-18. 프론트(nook-web)의 비밀번호 재설정 UI는 완성돼 있으나, **서버에 메일
> 발송 인프라가 없어 재설정 링크가 로그로만 출력**된다(`LoggingPasswordResetSender`).
> 이 문서 하나로 다음 세션에서 바로 이어서 구현할 수 있게 정리한다.

## 배경 — 지금 상태

- 인터페이스는 이미 분리돼 있다: `domain/auth/PasswordResetSender.kt`
  - `interface PasswordResetSender { fun send(email, rawToken) }`
  - 현재 구현 `LoggingPasswordResetSender` 는 `@ConditionalOnMissingBean(name=["smtpPasswordResetSender"])`.
    → **`smtpPasswordResetSender` 빈을 추가하면 로깅 구현은 자동으로 물러난다.** 딴 데 안 건드려도 됨.
- 즉 할 일은 **SMTP 구현체 하나 추가 + 설정**뿐이다.

## 비용 (질문 답)

메일 프로토콜/라이브러리는 무료. 발송 서버만 있으면 되고 **베타 규모는 0원**이다.

| 방식        | 비용        | 비고                                          |
| ----------- | ----------- | --------------------------------------------- |
| Gmail SMTP  | 무료        | 하루 ~500통, 2FA + 앱 비밀번호. **베타 권장** |
| AWS SES     | 사실상 무료 | EC2와 궁합. 프리티어 후 1,000통당 $0.10       |
| SendGrid 등 | 무료 티어   | 일 100~300통                                  |

→ **Gmail SMTP로 시작**을 권장(가장 빠르게 0원으로 뚫림).

## 구현 단계

### 1. 의존성 (`build.gradle.kts`)

```kotlin
implementation("org.springframework.boot:spring-boot-starter-mail")
```

### 2. 설정 (`application.yaml` / `application-prod.yaml`)

```yaml
spring:
  mail:
    host: smtp.gmail.com
    port: 587
    username: ${MAIL_USERNAME:}
    password: ${MAIL_PASSWORD:}   # Gmail 앱 비밀번호 (일반 비번 아님)
    properties:
      mail.smtp.auth: true
      mail.smtp.starttls.enable: true
app:
  password-reset:
    base-url: ${PASSWORD_RESET_BASE_URL:https://<프론트-배포주소>/reset-password}
```

`.env.example` 에도 `MAIL_USERNAME=`, `MAIL_PASSWORD=`, `PASSWORD_RESET_BASE_URL=` 추가.

### 3. 구현체 (`domain/auth/SmtpPasswordResetSender.kt`)

```kotlin
@Component("smtpPasswordResetSender")   // 이 이름이 있어야 LoggingPasswordResetSender가 물러남
@ConditionalOnProperty(name = ["spring.mail.host"])   // 메일 설정 있을 때만 활성
class SmtpPasswordResetSender(
    private val mailSender: JavaMailSender,
    @Value("\${app.password-reset.base-url:http://localhost:5173/reset-password}")
    private val baseUrl: String,
) : PasswordResetSender {
    override fun send(email: String, rawToken: String) {
        val link = "$baseUrl?token=$rawToken"
        val msg = mailSender.createMimeMessage()
        MimeMessageHelper(msg, "UTF-8").apply {
            setTo(email)
            setSubject("[Nook] 비밀번호 재설정 안내")
            setText(/* 링크 포함 HTML. 30분 만료 안내 */, true)
        }
        mailSender.send(msg)
    }
}
```

- ⚠️ **미가입 이메일에도 성공을 반환하는 서버 정책은 그대로 둔다**(계정 존재 노출 방지).
  발송 실패(SMTP 오류) 시 사용자에게 실패를 노출할지 여부는 이 정책과 충돌하지 않게 처리 —
  로그로만 남기고 응답은 동일하게.
- HTML 본문은 이모지 없이, 링크는 30분 만료임을 명시(프론트 문구와 일치).

### 4. Gmail 앱 비밀번호 발급 (사용자 작업)

1. Google 계정 → 보안 → 2단계 인증 **켜기** (앱 비밀번호는 2FA 필수)
2. 앱 비밀번호 생성 → 16자리를 `MAIL_PASSWORD` 에 넣기 (일반 로그인 비번 아님)

## 검증 (반드시 실제 발송까지)

- [ ] 로컬/서버에서 `MAIL_USERNAME/PASSWORD` 채우고 기동 → `smtpPasswordResetSender` 빈이 뜨는지
      (`LoggingPasswordResetSender` 가 물러났는지) 로그 확인
- [ ] 프론트 `/reset-password` 에서 **실제 가입 이메일**로 요청 → **메일함에 실제 도착** 확인
- [ ] 메일 링크 클릭 → `/reset-password?token=...` → 새 비밀번호 설정 → 새 비번으로 로그인
      (이게 7/16 일지에서 "토큰 끝까지 검증 못 함"으로 남은 부분 — SMTP 되면 그때 완결)
- [ ] 미가입 이메일 요청 시에도 화면은 동일하게 "보냈다"고 나오는지(계정 노출 방지 유지)

## 관련

- 프론트: `nook-web/src/pages/auth/ResetPasswordPage.tsx` (UI 완성됨)
- 7/16-2 일지: SMTP 부재로 재설정 2단계 토큰 검증을 끝내지 못했다고 기록됨
