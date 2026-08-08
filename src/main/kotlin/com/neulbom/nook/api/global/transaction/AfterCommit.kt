package com.neulbom.nook.api.global.transaction

import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager

/**
 * 트랜잭션이 **커밋된 뒤에** 실행할 일을 예약한다.
 *
 * ## 왜 필요한가
 *
 * 트랜잭션 안에서 바깥 세계를 건드리면(스케줄 등록, 메일 발송, MQTT 발행) 그 효과는
 * 되돌릴 수 없는데 DB 는 되돌아간다. 뒤에서 예외가 나면 이렇게 어긋난다:
 *
 * - 저장은 취소됐는데 급수 스케줄은 등록돼 있다 → 화면에 없는 설정으로 물이 나간다.
 * - 사용자 저장은 취소됐는데 재설정 메일은 나갔다 → 링크를 눌러도 "만료된 링크"가 뜬다.
 *
 * 반대 방향도 같다. 커밋 전에 스케줄을 취소해 두면, 롤백된 뒤에도 취소는 그대로 남아
 * 서버를 재시작하기 전까지 그 기기에는 물이 나가지 않는다.
 *
 * ## 트랜잭션이 없을 때
 *
 * 그대로 즉시 실행한다. 트랜잭션 밖에서 부른다는 것은 "커밋을 기다릴 필요가 없다"는 뜻이고,
 * 여기서 조용히 건너뛰면 스케줄이 등록되지 않는 쪽이 더 나쁘다.
 */
object AfterCommit {

    /**
     * @param action 커밋 성공 후 실행할 작업. 롤백되면 실행되지 않는다.
     */
    fun execute(action: () -> Unit) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action()
            return
        }
        TransactionSynchronizationManager.registerSynchronization(
            object : TransactionSynchronization {
                override fun afterCommit() = action()
            },
        )
    }
}
