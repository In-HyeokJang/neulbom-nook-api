package com.neulbom.nook.api.domain.user

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.OffsetDateTime
import java.util.UUID

interface UserRepository : JpaRepository<User, UUID> {
    fun findByEmail(email: String): User?
    fun existsByEmail(email: String): Boolean

    // [NOTE] 아래 3개도 'isDeleted'/'isActive'의 is 접두사로 인해 파생 쿼리가 동작하지 않아 @Query 사용
    @Query("SELECT COUNT(u) FROM User u WHERE u.isDeleted = false")
    fun countByIsDeletedFalse(): Long

    @Query("SELECT COUNT(u) FROM User u WHERE u.isActive = true AND u.isDeleted = false")
    fun countByIsActiveTrueAndIsDeletedFalse(): Long

    @Query("SELECT COUNT(u) FROM User u WHERE u.createdAt > :createdAt AND u.isDeleted = false")
    fun countByCreatedAtAfterAndIsDeletedFalse(@Param("createdAt") createdAt: OffsetDateTime): Long

    // [NOTE] Kotlin Boolean 프로퍼티 'isDeleted'의 is 접두사로 인해
    // Spring Data 쿼리 파생이 동작하지 않아 @Query 사용
    @Query("SELECT u FROM User u WHERE u.email = :email AND u.isDeleted = false")
    fun findByEmailAndIsDeletedFalse(@Param("email") email: String): User?

    /** 활성 사용자 중 동일 닉네임 존재 여부 (게시판 중복 방지용) */
    @Query("SELECT COUNT(u) > 0 FROM User u WHERE u.nickname = :nickname AND u.isDeleted = false")
    fun existsByNicknameActive(@Param("nickname") nickname: String): Boolean

    /** 활성 사용자 중 본인 제외 동일 닉네임 존재 여부 (닉네임 수정 시 중복 방지용) */
    @Query("SELECT COUNT(u) > 0 FROM User u WHERE u.nickname = :nickname AND u.isDeleted = false AND u.id <> :excludeId")
    fun existsByNicknameActiveExcluding(@Param("nickname") nickname: String, @Param("excludeId") excludeId: UUID): Boolean

    /**
     * 아이디(이메일) 찾기 — 이름 + 전화번호가 모두 일치하는 활성 사용자.
     *
     * 한 사람이 여러 계정을 만들 수 있으므로 목록으로 반환한다.
     * 이름/전화번호가 없는 기존 가입자는 조회되지 않는다(V15 참조).
     */
    @Query("SELECT u FROM User u WHERE u.name = :name AND u.phone = :phone AND u.isDeleted = false ORDER BY u.createdAt")
    fun findAllByNameAndPhoneActive(@Param("name") name: String, @Param("phone") phone: String): List<User>

    /** 관리자 사용자 검색 — 이메일/닉네임 부분일치(대소문자 무시), 소프트삭제 제외, 최신순. q가 null/빈문자면 전체. */
    @Query(
        """
        SELECT u FROM User u
        WHERE u.isDeleted = false
          AND (:q IS NULL OR :q = ''
               OR LOWER(u.email) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(u.nickname) LIKE LOWER(CONCAT('%', :q, '%')))
        ORDER BY u.createdAt DESC
        """,
    )
    fun searchForAdmin(@Param("q") q: String?, pageable: Pageable): Page<User>
}
