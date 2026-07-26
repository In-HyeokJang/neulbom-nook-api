package com.neulbom.nook.api.domain.admin.dto

/** 비밀번호 강제 초기화 결과 — 임시 비밀번호는 이 응답에서만 노출된다. */
data class TempPasswordResponse(
    val temporaryPassword: String,
)
