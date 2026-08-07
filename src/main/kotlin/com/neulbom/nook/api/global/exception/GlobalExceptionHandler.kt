package com.neulbom.nook.api.global.exception

import com.neulbom.nook.api.global.mqtt.MqttPublishException
import com.neulbom.nook.api.global.response.ApiResponse
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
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

    /**
     * MQTT 발행 실패 → 503.
     *
     * 이 경로가 없던 시절에는 발행 실패가 로그로만 남고 응답은 200이었다. 브로커가 죽어도
     * 화면에는 "명령을 보냈습니다"가 떴다는 뜻이다. 기기 제어는 지금 당장 안 되는 것이므로
     * 500(서버 잘못)이 아니라 503(지금은 못 함)이 맞다.
     *
     * 주의: 503이 아니라고 해서 기기가 명령을 받았다는 뜻은 아니다. 발행은 비동기라
     * 브로커까지 갔는지까지만 알 수 있다. 실제 실행 여부는 기기 ACK가 있어야 한다(X-1).
     */
    @ExceptionHandler(MqttPublishException::class)
    fun handleMqttPublishException(e: MqttPublishException): ResponseEntity<ApiResponse<Nothing>> {
        log.error("MQTT 발행 실패 — 503 반환. topic={}", e.topic, e)
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(
            ApiResponse.error(
                "MQTT_PUBLISH_FAILED",
                "명령을 기기로 보내지 못했습니다. 잠시 후 다시 시도해 주세요.",
            ),
        )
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
