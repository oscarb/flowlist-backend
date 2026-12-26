package se.oscarb.flowlist.user.service

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.annotation.Import
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import se.oscarb.flowlist.common.testing.PostgresTestConfiguration
import se.oscarb.flowlist.user.infra.database.entities.UserEntity
import se.oscarb.flowlist.user.infra.database.repositories.UserRepository
import se.oscarb.flowlist.user.infra.security.PasswordHasher
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Registration against real Postgres. @DataJpaTest normally wraps each test in a transaction, which
 * would delay the INSERT and hide how the service behaves in production. So that's switched off here,
 * and each test's rows are deleted instead of rolled back.
 */
@DataJpaTest
@Import(PostgresTestConfiguration::class, RegistrationService::class, PasswordHasher::class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@ExtendWith(OutputCaptureExtension::class)
class RegistrationServiceDatabaseTest(
    @Autowired private val service: RegistrationService,
    @Autowired private val users: UserRepository,
    @Autowired private val passwordHasher: PasswordHasher,
) {

    @AfterEach
    fun deleteUsers() = users.deleteAll()

    @Test
    fun `a new user is stored unverified, with a lowercase email and a hashed password`() {
        service.register("Anna@Example.com", " Anna ", " correct horse battery ")

        val user = assertNotNull(users.findByEmail("anna@example.com"))
        assertEquals("Anna", user.displayName)
        assertFalse(user.hasEmailVerified)
        // The spaces are part of the password
        assertTrue(passwordHasher.matches(" correct horse battery ", user.hashedPassword))
    }

    @Test
    fun `registering a taken email leaves the existing account unchanged`() {
        service.register("anna@example.com", "Anna", "correct horse battery")

        service.register("ANNA@example.com", "Mallory", "another long password")

        val user = users.findAll().single()
        assertEquals("Anna", user.displayName)
        assertTrue(passwordHasher.matches("correct horse battery", user.hashedPassword))
    }

    @Test
    fun `simultaneous registrations with the same email create one account`(output: CapturedOutput) {
        val requests = 10
        val everyoneHasLookedUp = CyclicBarrier(requests)
        // Holds each request until all have seen a free email, so the race happens on every run
        val racingUsers = object : UserRepository by users {
            override fun findByEmail(email: String): UserEntity? =
                users.findByEmail(email).also { everyoneHasLookedUp.await(30, TimeUnit.SECONDS) }
        }
        val racingService = RegistrationService(racingUsers, passwordHasher)

        Executors.newFixedThreadPool(requests).use { executor ->
            val registrations = List(requests) {
                Callable { racingService.register("anna@example.com", "Anna", "correct horse battery") }
            }
            // get() rethrows if a registration failed
            executor.invokeAll(registrations).forEach { it.get() }
        }

        assertEquals(1, users.count())
        // Hibernate logs the constraint errors, but must not log whose email it was
        assertTrue("users_email_key" in output)
        assertFalse("anna@example.com" in output)
    }
}
