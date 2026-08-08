package com.neulbom.nook.api.domain.auth

/**
 * 메일을 보내지 못한 경우.
 *
 * 공개 재설정 요청(`/auth/password/reset-request`)에서는 이 실패를 **삼켜야 한다.**
 * 성공과 실패의 응답이 달라지면 그 엔드포인트가 "이 이메일로 가입한 사람이 있는가"를
 * 알려주는 조회기가 된다.
 *
 * 반대로 관리자의 강제 초기화는 대상 계정이 있다는 걸 이미 알고 하는 조치다. 숨길 것이
 * 없고, 오히려 발송 실패를 모르면 안 된다 — 관리자는 "메일 보냈습니다"를 보고 그 사실을
 * 사용자에게 전달하는데, 정작 메일은 오지 않아 사용자는 오지 않는 메일을 기다리게 된다.
 * 그래서 관리자 경로에서는 이 예외가 그대로 올라간다.
 */
class MailDeliveryException(
    val recipient: String,
    cause: Throwable? = null,
) : RuntimeException("메일 발송 실패. to=$recipient", cause)
