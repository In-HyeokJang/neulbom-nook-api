package com.neulbom.nook.api.domain.user

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface UserRepository : JpaRepository<User, UUID> {
    fun findByEmail(email: String): User?
    fun existsByEmail(email: String): Boolean

    // [NOTE] Kotlin Boolean 프로퍼티 'isDeleted'의 is 접두사로 인해
    // Spring Data 쿼리 파생(findByEmailAndIsDeletedFalse)이 동작하지 않아 @Query 사용
    @Query("SELECT u FROM User u WHERE u.email = :email AND u.isDeleted = false")
    fun findByEmailAndIsDeletedFalse(@Param("email") email: String): User?
}
