package com.neulbom.nook.api.domain.auth

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime

/**
 * 쓸 수 없게 된 토큰을 주기적으로 지운다.
 *
 * 두 테이블 모두 **쓰기만 하고 지우는 곳이 없었다.** 로그인할 때마다 refresh 토큰이 한 행씩
 * 쌓이고, 비밀번호를 잊을 때마다 재설정 토큰이 쌓인다. 만료된 뒤에도 행은 남는다.
 * 기능상 해가 없어 보이지만 —
 *
 * - 아무도 안 보는 테이블이라 문제를 알아채는 시점이 늦다. 디스크가 찼을 때 알게 된다.
 * - `findByToken` / `findByTokenHash` 는 인증 핫패스인데, 그 인덱스가 계속 커진다.
 * - 토큰 해시는 그 자체로 민감한 값이다. 쓸 일이 없어진 값을 계속 들고 있을 이유가 없다.
 *
 * 하루 한 번이면 충분하다. 실시간성이 필요한 일이 아니고, 지우지 못한 행이 하루 더
 * 남아도 아무 문제가 없다.
 */
@Component
class ExpiredTokenCleaner(
    private val refreshTokenRepository: RefreshTokenRepository,
    private val passwordResetTokenRepository: PasswordResetTokenRepository,

    /**
     * 재설정 토큰을 지우기 전에 남겨 두는 기간(일).
     *
     * 만료·사용된 토큰이라도 잠깐은 남겨 둔다. 방금 링크를 쓴 사람이 뒤로 가기로 다시
     * 들어왔을 때 "이미 사용된 링크입니다"와 "그런 링크는 없습니다"는 다른 안내다.
     * 행이 사라지면 뒤엣것이 되어, 사용자는 자기가 방금 한 일을 부정당한다.
     */
    @Value("\${auth.token-cleanup.reset-token-retention-days:7}") private val resetTokenRetentionDays: Long,
) {

    private val log = LoggerFactory.getLogger(javaClass)

    /**
     * 매일 새벽 4시(서버 시간)에 실행한다.
     *
     * `@Scheduled` 는 예외를 로그로 남기고 삼키므로 다음 날 다시 시도된다.
     * 여기서 굳이 잡으면 트랜잭션이 롤백 표시된 채 커밋 시점에 또 터져 로그만 두 겹이 된다.
     */
    @Scheduled(cron = "\${auth.token-cleanup.cron:0 0 4 * * *}")
    @Transactional
    fun cleanUp() {
        val now = OffsetDateTime.now()

        val refreshDeleted = refreshTokenRepository.deleteExpired(now)
        val resetDeleted = passwordResetTokenRepository.deleteUnusableCreatedBefore(
            now = now,
            cutoff = now.minusDays(resetTokenRetentionDays),
        )

        // 0건일 때도 남긴다 — 이 배치가 돌고는 있는지 확인할 방법이 이 로그뿐이다.
        log.info("만료 토큰 정리 완료. refresh={}건, reset={}건 삭제", refreshDeleted, resetDeleted)
    }
}
