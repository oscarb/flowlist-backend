package se.oscarb.flowlist.user.service

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.hibernate.exception.ConstraintViolationException
import org.junit.jupiter.api.assertThrows
import org.springframework.dao.DataIntegrityViolationException
import se.oscarb.flowlist.user.infra.database.entities.UserEntity
import se.oscarb.flowlist.user.infra.database.repositories.UserRepository
import se.oscarb.flowlist.user.infra.security.PasswordHasher
import java.sql.SQLException
import kotlin.test.Test
import kotlin.test.assertSame

/** The paths that are hard to reach with a real database. See [RegistrationServiceDatabaseTest] for the rest. */
class RegistrationServiceTest {

    private val users = mockk<UserRepository>()
    private val passwordHasher = mockk<PasswordHasher> { every { hash(any()) } returns "hash" }
    private val service = RegistrationService(users, passwordHasher)

    @Test
    fun `the password is hashed before the lookup, also when the email is taken`() {
        every { users.findByEmail("anna@example.com") } returns
            UserEntity(email = "anna@example.com", displayName = "Anna", hashedPassword = "hash")

        register()

        verifyOrder {
            passwordHasher.hash(PASSWORD)
            users.findByEmail("anna@example.com")
        }
        verify(exactly = 0) { users.save(any()) }
    }

    @Test
    fun `losing the race for an email looks like a normal registration`() {
        every { users.findByEmail(any()) } returns null
        every { users.save(any()) } throws violationOf("users_email_key")

        register()
    }

    @Test
    fun `other constraint violations are not swallowed`() {
        val violation = violationOf("users_email_lowercase_check")
        every { users.findByEmail(any()) } returns null
        every { users.save(any()) } throws violation

        assertSame(violation, assertThrows<DataIntegrityViolationException> { register() })
    }

    private fun register() = service.register("anna@example.com", "Anna", PASSWORD)

    private fun violationOf(constraint: String) = DataIntegrityViolationException(
        "violation",
        ConstraintViolationException("violation", SQLException(), constraint),
    )

    private companion object {
        const val PASSWORD = "correct horse battery"
    }
}
