package com.neulbom.nook.api.domain.user

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface UserRepository : JpaRepository<User, UUID> {
    fun findByEmail(email: String): User?
    fun existsByEmail(email: String): Boolean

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
}
