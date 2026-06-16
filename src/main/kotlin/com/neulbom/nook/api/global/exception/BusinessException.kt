package com.neulbom.nook.api.global.exception

import org.springframework.http.HttpStatus

class BusinessException(
    val errorCode: String,
    override val message: String,
    val status: HttpStatus = HttpStatus.BAD_REQUEST,
) : RuntimeException(message)
