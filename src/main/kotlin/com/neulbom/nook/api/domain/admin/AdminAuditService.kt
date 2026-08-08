package com.neulbom.nook.api.domain.admin

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * 관리자 변경 작업을 감사 로그로 기록한다. Plan 2의 관리자 API가 각 변경 직후 호출한다.
 *
 * ## 왜 별도 트랜잭션인가
 *
 * 예전에는 호출자의 트랜잭션에 그대로 얹혔다(`REQUIRED`). 그러면 호출자가 뒤에서 롤백될 때
 * 감사 기록도 같이 사라진다. 감사 로그는 "무슨 일이 있었는지"를 남기려고 있는 것이라,
 * 사라지면 안 되는 쪽이 바로 이 기록이다. 관리자가 어떤 계정을 건드렸는데 뒤 단계에서
 * 실패해 롤백됐다면, 그 사실 자체가 남아 있어야 나중에 무슨 일이 있었는지 알 수 있다.
 *
 * 대가는 반대 방향이다 — 호출자가 롤백되면 "일어나지 않은 작업"의 기록이 남는다.
 * 감사 로그에서는 이쪽이 낫다. 없는 기록은 조사할 수 없지만, 남은 기록은 대조해서
 * 걸러낼 수 있다.
 */
@Service
class AdminAuditService(
    private val repository: AdminAuditLogRepository,
) {
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun record(
        adminId: UUID,
        adminEmail: String,
        action: AuditAction,
        targetType: String? = null,
        targetId: UUID? = null,
        detail: String? = null,
        ip: String? = null,
    ) {
        repository.save(
            AdminAuditLog(
                adminId = adminId,
                adminEmail = adminEmail,
                action = action,
                targetType = targetType,
                targetId = targetId,
                detail = detail,
                ip = ip,
            ),
        )
    }
}
