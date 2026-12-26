package se.oscarb.flowlist.user.api.mappers

import se.oscarb.flowlist.common.domain.UserId
import se.oscarb.flowlist.user.api.dto.UserDto
import se.oscarb.flowlist.user.domain.User
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class UserDtoMappersTest {

    @Test
    fun `a user maps to its DTO`() {
        val id = UUID.randomUUID()
        val user = User(UserId(id), displayName = "Anna", email = "anna@example.com", hasEmailVerified = true)

        val expected = UserDto(id, email = "anna@example.com", displayName = "Anna", hasEmailVerified = true)
        assertEquals(expected, user.toUserDto())
    }
}
