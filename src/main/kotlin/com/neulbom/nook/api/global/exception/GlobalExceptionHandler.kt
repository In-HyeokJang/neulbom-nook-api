package com.neulbom.nook.api.global.exception

import com.neulbom.nook.api.global.response.ApiResponse
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@RestControllerAdvice
class GlobalExceptionHandler {

    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(BusinessException::class)
    fun handleBusinessException(e: BusinessException): ResponseEntity<ApiResponse<Nothing>> {
        // 비즈니스 예외는 예상 가능한 흐름이므로 WARN — 스택트레이스 없이 코드/상태만 기록해 traceId 로 추적
        log.warn("비즈니스 예외 [{}] {}: {}", e.errorCode, e.status, e.message)
        return ResponseEntity.status(e.status).body(ApiResponse.error(e.errorCode, e.message))
    }

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidationException(e: MethodArgumentNotValidException): ResponseEntity<ApiResponse<Nothing>> {
        val message = e.bindingResult.fieldErrors.firstOrNull()?.defaultMessage ?: "유효하지 않은 요청입니다."
        log.debug("검증 실패: {}", message)
        return ResponseEntity.badRequest().body(ApiResponse.error("VALIDATION_ERROR", message))
    }

    /**
     * JPA unique 제약 위반 등 DB 무결성 오류를 처리합니다.
     * 예: 이미 설정이 존재하는 기기에 중복 insert 시도
     */
    @ExceptionHandler(DataIntegrityViolationException::class)
    fun handleDataIntegrityViolation(e: DataIntegrityViolationException): ResponseEntity<ApiResponse<Nothing>> {
        log.warn("데이터 무결성 오류: {}", e.mostSpecificCause.message)
        return ResponseEntity.badRequest()
            .body(ApiResponse.error("DATA_CONFLICT", "데이터 충돌이 발생했습니다. 이미 존재하는 데이터일 수 있습니다."))
    }

    @ExceptionHandler(Exception::class)
    fun handleException(e: Exception): ResponseEntity<ApiResponse<Nothing>> {
        log.error("Unhandled exception", e)
        return ResponseEntity.internalServerError()
            .body(ApiResponse.error("INTERNAL_ERROR", "서버 내부 오류가 발생했습니다."))
    }
}
