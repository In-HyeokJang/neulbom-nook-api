package com.neulbom.nook.api.domain.admin.dto

/**
 * 비밀번호 강제 초기화 결과 — 재설정 메일을 어디로 보냈는지만 알려준다.
 *
 * 토큰이나 비밀번호는 담지 않는다. 관리자 화면에 새 로그인 수단이 노출되면
 * 메일 트리거 방식으로 바꾼 의미가 없어진다.
 *
 * @property email            재설정 메일을 보낸 주소
 * @property expiresInMinutes 링크 유효 시간(분)
 */
data class PasswordResetTriggerResponse(
    val email: String,
    val expiresInMinutes: Long,
)
