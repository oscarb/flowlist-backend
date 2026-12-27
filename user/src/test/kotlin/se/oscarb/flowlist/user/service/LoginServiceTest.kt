package se.oscarb.flowlist.user.service

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.assertThrows
import se.oscarb.flowlist.user.domain.InvalidCredentialsException
import se.oscarb.flowlist.user.infra.database.entities.UserEntity
import se.oscarb.flowlist.user.infra.database.repositories.UserRepository
import se.oscarb.flowlist.user.infra.security.PasswordHasher
import kotlin.test.Test

/** Logins that fail. See [SessionServiceDatabaseTest] and the app's LoginFlowTest for the ones that work. */
class LoginServiceTest {

    private val users = mockk<UserRepository>()
    private val passwordHasher = mockk<PasswordHasher> {
        every { hash(any()) } returns "dummy-hash"
        every { matches(any(), any()) } returns false
        every { matches(PASSWORD, "annas-hash") } returns true
    }
    private val sessionService = mockk<SessionService>()
    private val service = LoginService(users, passwordHasher, sessionService)

    @Test
    fun `an unknown email still costs one password check`() {
        every { users.findByEmail("anna@example.com") } returns null

        assertLoginFails(PASSWORD)

        verify(exactly = 1) { passwordHasher.matches(PASSWORD, "dummy-hash") }
    }

    @Test
    fun `an unknown email fails even if the password matches the dummy hash`() {
        every { users.findByEmail("anna@example.com") } returns null
        every { passwordHasher.matches(any(), "dummy-hash") } returns true

        assertLoginFails(PASSWORD)
    }

    @Test
    fun `a wrong password fails`() {
        every { users.findByEmail("anna@example.com") } returns anna(hasEmailVerified = true)

        assertLoginFails("wrong")

        verify(exactly = 1) { passwordHasher.matches(any(), any()) }
    }

    @Test
    fun `an unverified email fails with the right password, after checking it`() {
        every { users.findByEmail("anna@example.com") } returns anna(hasEmailVerified = false)

        assertLoginFails(PASSWORD)

        verify(exactly = 1) { passwordHasher.matches(PASSWORD, "annas-hash") }
    }

    private fun assertLoginFails(password: String) {
        // Also covers the lookup: emails are stored in lowercase
        assertThrows<InvalidCredentialsException> { service.login("Anna@Example.com", password) }
        verify(exactly = 0) { sessionService.startSession(any()) }
    }

    private fun anna(hasEmailVerified: Boolean) =
        UserEntity("anna@example.com", "Anna", hashedPassword = "annas-hash", hasEmailVerified)

    private companion object {
        const val PASSWORD = "correct horse battery"
    }
}
