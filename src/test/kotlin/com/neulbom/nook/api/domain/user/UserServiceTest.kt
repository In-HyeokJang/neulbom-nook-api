package com.neulbom.nook.api.domain.user

import com.neulbom.nook.api.domain.user.dto.UserUpdateRequest
import com.neulbom.nook.api.global.exception.BusinessException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.util.Optional
import java.util.UUID

/**
 * UserService 단위 테스트.
 * 프로필 조회 및 수정 로직을 검증합니다.
 */
@ExtendWith(MockitoExtension::class)
class UserServiceTest {

    @Mock private lateinit var userRepository: UserRepository
    private lateinit var userService: UserService

    private val userId = UUID.randomUUID()

    @BeforeEach
    fun setUp() {
        userService = UserService(userRepository)
    }

    @Test
    fun `getMe returns UserResponse for active user`() {
        // given
        val user = User(email = "user@test.com", passwordHash = "hash", nickname = "홍길동")
        // JPA @GeneratedValue는 단위 테스트에서 동작하지 않으므로 reflection으로 id 주입
        injectId(user, userId)
        `when`(userRepository.findById(userId)).thenReturn(Optional.of(user))

        // when
        val result = userService.getMe(userId)

        // then
        assertEquals("홍길동", result.nickname)
        assertEquals("user@test.com", result.email)
        assertEquals(userId, result.id)
    }

    @Test
    fun `getMe throws BusinessException when user not found`() {
        // given
        `when`(userRepository.findById(userId)).thenReturn(Optional.empty())

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            userService.getMe(userId)
        }
        assertEquals("USER_NOT_FOUND", ex.errorCode)
    }

    @Test
    fun `getMe throws BusinessException when user is deleted`() {
        // given
        val deletedUser = User(email = "user@test.com", passwordHash = "hash", nickname = "삭제됨", isDeleted = true)
        `when`(userRepository.findById(userId)).thenReturn(Optional.of(deletedUser))

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            userService.getMe(userId)
        }
        assertEquals("USER_NOT_FOUND", ex.errorCode)
    }

    @Test
    fun `updateMe updates nickname successfully`() {
        // given
        val user = User(email = "user@test.com", passwordHash = "hash", nickname = "기존닉네임")
        // JPA @GeneratedValue는 단위 테스트에서 동작하지 않으므로 reflection으로 id 주입
        injectId(user, userId)
        `when`(userRepository.findById(userId)).thenReturn(Optional.of(user))

        // when
        val result = userService.updateMe(userId, UserUpdateRequest(nickname = "새닉네임"))

        // then
        assertEquals("새닉네임", result.nickname)
    }

    /** User.id(val, null default)에 UUID를 직접 주입한다. JPA가 없는 단위 테스트용 헬퍼. */
    private fun injectId(user: User, id: UUID) {
        val idField = User::class.java.getDeclaredField("id")
        idField.isAccessible = true
        idField.set(user, id)
    }
}
