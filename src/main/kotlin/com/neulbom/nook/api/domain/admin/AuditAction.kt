package com.neulbom.nook.api.domain.admin

/** 감사 로그에 기록되는 관리자 행위 종류. DB에는 name()이 문자열로 저장된다. */
enum class AuditAction {
    USER_ROLE_CHANGE,
    USER_SUSPEND,
    USER_ACTIVATE,
    USER_DELETE,
    USER_PASSWORD_RESET,
    DEVICE_PROVISION,
    DEVICE_KEY_REISSUE,
    ADMIN_LOGIN,
}
