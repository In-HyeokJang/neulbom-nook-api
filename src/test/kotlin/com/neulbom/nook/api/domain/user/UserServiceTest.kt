package com.neulbom.nook.api.domain.user

import com.neulbom.nook.api.domain.auth.RefreshTokenRepository
import com.neulbom.nook.api.domain.device.DeviceService
import com.neulbom.nook.api.domain.user.dto.UserUpdateRequest
import com.neulbom.nook.api.global.exception.BusinessException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.verify
import org.mockito.junit.jupiter.MockitoExtension
import java.util.Optional
import java.util.UUID

/**
 * UserService 단위 테스트.
 * 프로필 조회/수정 및 회원 탈퇴 로직을 검증합니다.
 */
@ExtendWith(MockitoExtension::class)
class UserServiceTest {

    @Mock private lateinit var userRepository: UserRepository
    @Mock private lateinit var deviceService: DeviceService
    @Mock private lateinit var refreshTokenRepository: RefreshTokenRepository
    private lateinit var userService: UserService

    private val userId = UUID.randomUUID()

    @BeforeEach
    fun setUp() {
        userService = UserService(userRepository, deviceService, refreshTokenRepository)
    }

    @Test
    fun `getMe returns UserResponse for active user`() {
        // given
        val user = User(email = "user@test.com", passwordHash = "hash", nickname = "홍길동")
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
    fun `updateMe updates nickname when no duplicate`() {
        // given
        val user = User(email = "user@test.com", passwordHash = "hash", nickname = "기존닉네임")
        injectId(user, userId)
        `when`(userRepository.findById(userId)).thenReturn(Optional.of(user))
        `when`(userRepository.existsByNicknameActiveExcluding("새닉네임", userId)).thenReturn(false)

        // when
        val result = userService.updateMe(userId, UserUpdateRequest(nickname = "새닉네임"))

        // then
        assertEquals("새닉네임", result.nickname)
    }

    @Test
    fun `updateMe throws BusinessException when nickname duplicated`() {
        // given
        val user = User(email = "user@test.com", passwordHash = "hash", nickname = "기존닉네임")
        injectId(user, userId)
        `when`(userRepository.findById(userId)).thenReturn(Optional.of(user))
        `when`(userRepository.existsByNicknameActiveExcluding("중복닉네임", userId)).thenReturn(true)

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            userService.updateMe(userId, UserUpdateRequest(nickname = "중복닉네임"))
        }
        assertEquals("NICKNAME_DUPLICATE", ex.errorCode)
    }

    @Test
    fun `withdraw deactivates devices and soft-deletes user`() {
        // given
        val user = User(email = "user@test.com", passwordHash = "hash", nickname = "탈퇴자")
        injectId(user, userId)
        `when`(userRepository.findById(userId)).thenReturn(Optional.of(user))

        // when
        userService.withdraw(userId)

        // then
        verify(deviceService).deactivateAllByUserId(userId)
        verify(refreshTokenRepository).deleteAllByUserId(userId)
        assertEquals(true, user.isDeleted)
    }

    @Test
    fun `withdraw throws BusinessException when user already deleted`() {
        // given
        val deletedUser = User(email = "user@test.com", passwordHash = "hash", nickname = "이미탈퇴", isDeleted = true)
        `when`(userRepository.findById(userId)).thenReturn(Optional.of(deletedUser))

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            userService.withdraw(userId)
        }
        assertEquals("USER_NOT_FOUND", ex.errorCode)
    }

    /** User.id(val, null default)에 UUID를 직접 주입한다. JPA가 없는 단위 테스트용 헬퍼. */
    private fun injectId(user: User, id: UUID) {
        val idField = User::class.java.getDeclaredField("id")
        idField.isAccessible = true
        idField.set(user, id)
    }
}
