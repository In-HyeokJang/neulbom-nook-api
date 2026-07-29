package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.admin.dto.AdminAuditLogResponse
import com.neulbom.nook.api.global.exception.BusinessException
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** 관리자 감사로그 조회(조회 전용). action 필터는 선택. */
@Service
@Transactional(readOnly = true)
class AdminAuditQueryService(
    private val repository: AdminAuditLogRepository,
) {
    fun list(action: String?, pageable: Pageable): Page<AdminAuditLogResponse> {
        val page = if (action.isNullOrBlank()) {
            repository.findAllByOrderByCreatedAtDesc(pageable)
        } else {
            val parsed = runCatching { AuditAction.valueOf(action) }.getOrElse {
                throw BusinessException("INVALID_ACTION", "알 수 없는 감사 action입니다.", HttpStatus.BAD_REQUEST)
            }
            repository.findByActionOrderByCreatedAtDesc(parsed, pageable)
        }
        return page.map(AdminAuditLogResponse::from)
    }
}
