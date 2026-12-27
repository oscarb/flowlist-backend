package se.oscarb.flowlist.user.api.dto

import se.oscarb.flowlist.common.domain.UserId
import se.oscarb.flowlist.user.api.mappers.toAuthenticatedUserDto
import se.oscarb.flowlist.user.domain.AuthenticatedUser
import se.oscarb.flowlist.user.domain.User
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Whatever ends up in a log line must not contain a password or token. */
class SecretsInToStringTest {

    @Test
    fun `a login request hides the password`() {
        assertFalse("s3cret" in LoginRequest("anna@example.com", "s3cret").toString())
    }

    @Test
    fun `a refresh token request hides the token`() {
        assertFalse("s3cret" in RefreshTokenRequest("s3cret").toString())
    }

    @Test
    fun `an authenticated user and its DTO hide the tokens`() {
        val user = User(UserId(UUID.randomUUID()), "Anna", "anna@example.com", hasEmailVerified = true)
        val authenticated = AuthenticatedUser(user, accessToken = "s3cret-access", refreshToken = "s3cret-refresh")
        val dto = authenticated.toAuthenticatedUserDto()

        assertEquals("s3cret-access", dto.accessToken)
        assertEquals("s3cret-refresh", dto.refreshToken)
        assertFalse("s3cret" in authenticated.toString())
        assertFalse("s3cret" in dto.toString())
    }
}
