package se.oscarb.flowlist.user.service

import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import se.oscarb.flowlist.common.infra.messaging.EventPublisher
import se.oscarb.flowlist.common.infra.messaging.RabbitMqConfig
import se.oscarb.flowlist.common.infra.security.JwtService
import se.oscarb.flowlist.common.testing.PostgresTestConfiguration
import se.oscarb.flowlist.user.domain.AuthenticatedUser
import se.oscarb.flowlist.user.domain.DisplayNameRequiredException
import se.oscarb.flowlist.user.domain.InvalidLoginCodeException
import se.oscarb.flowlist.user.domain.LoginCodeSender
import se.oscarb.flowlist.user.domain.TooManyLoginCodesException
import se.oscarb.flowlist.user.infra.database.repositories.LoginCodeRepository
import se.oscarb.flowlist.user.infra.database.repositories.SessionRepository
import se.oscarb.flowlist.user.infra.database.repositories.UserRepository
import se.oscarb.flowlist.user.infra.ratelimit.LoginCodeRateLimiter
import se.oscarb.flowlist.user.infra.security.LoginCodeGenerator
import se.oscarb.flowlist.user.infra.security.RefreshTokenGenerator
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Login codes against real Postgres, without the transaction @DataJpaTest puts around each test:
 * it would hide what the service commits when a login fails.
 */
@DataJpaTest(
    properties = [
        "flowlist.jwt.secret=0000000000000000000000000000000000000000000000000000000000000000",
        "flowlist.jwt.access-token-lifetime=15m",
        "flowlist.session.refresh-token-lifetime=30d",
        "flowlist.login-code.lifetime=10m",
    ],
)
@Import(
    PostgresTestConfiguration::class,
    LoginService::class,
    SessionService::class,
    JwtService::class,
    LoginCodeGenerator::class,
    RefreshTokenGenerator::class,
    // Saves events in the outbox table. Nothing sends them here
    EventPublisher::class,
    RabbitMqConfig::class,
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class LoginServiceDatabaseTest(
    @Autowired private val service: LoginService,
    @Autowired private val inbox: Inbox,
    @Autowired private val rateLimiter: LoginCodeRateLimiter,
    @Autowired private val users: UserRepository,
    @Autowired private val sessions: SessionRepository,
    @Autowired private val loginCodes: LoginCodeRepository,
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val transaction: TransactionTemplate,
) {

    /** Remembers the newest code sent to each email. */
    @TestConfiguration(proxyBeanMethods = false)
    class Inbox : LoginCodeSender {
        private val codes = mutableMapOf<String, String>()

        override fun send(email: String, code: String, lifetime: Duration) {
            codes[email] = code
        }

        fun codeFor(email: String): String = codes.getValue(email)
    }

    /** Allows everything unless a test says otherwise. LoginCodeRateLimiterTest tests the real one. */
    @TestConfiguration(proxyBeanMethods = false)
    class RateLimiterMock {
        @Bean
        fun rateLimiter() = mockk<LoginCodeRateLimiter>(relaxUnitFun = true)
    }

    @AfterEach
    fun cleanUp() {
        clearMocks(rateLimiter)
        users.deleteAll()
        jdbc.update("DELETE FROM user_service.login_codes")
        jdbc.update("DELETE FROM common.outbox")
    }

    @Test
    fun `a code lasts 10 minutes and allows 5 guesses`() {
        requestCode("Anna@Example.com")

        val stored = assertNotNull(loginCodes.findByEmail(ANNA))
        assertEquals(5, stored.attemptsLeft)
        val remaining = Duration.between(Instant.now(), stored.expiresAt)
        assertTrue(remaining in Duration.ofMinutes(9)..Duration.ofMinutes(10), "expires in $remaining")
    }

    @Test
    fun `a new email with a name creates an account`() {
        val code = requestCode()

        val [user, _, _] = service.login("Anna@Example.com", code, " Anna ")

        assertEquals("Anna", user.displayName)
        assertEquals(ANNA, user.email)
        assertEquals(user.id.value, users.findByEmail(ANNA)?.id)
        assertEquals(1, sessions.count())
    }

    @Test
    fun `an existing user logs in and keeps their name`() {
        val first = signUp()

        val second = service.login(ANNA, requestCode(), "Mallory")

        assertEquals(first.user, second.user)
        assertEquals(1, users.count())
        assertEquals(2, sessions.count())
    }

    @Test
    fun `only a new account publishes user_created`() {
        val user = signUp().user
        service.login(ANNA, requestCode(), null)

        val event = jdbc.queryForMap("SELECT * FROM common.outbox")
        assertEquals("user", event["exchange"])
        assertEquals("user.created", event["routing_key"])
        assertEquals("user.created", event["event_type"])
        assertContains(event["payload"].toString(), user.id.value.toString())
    }

    @Test
    fun `an account that is rolled back publishes nothing`() {
        val code = requestCode()

        transaction.executeWithoutResult {
            service.login(ANNA, code, "Anna")
            assertEquals(1, outboxSize())
            it.setRollbackOnly()
        }

        assertEquals(0, users.count())
        assertEquals(0, outboxSize())
    }

    @Test
    fun `a new email without a name keeps the code usable, also on the last guess`() {
        val code = requestCode()
        repeat(4) { assertRejected(wrong(code)) }

        repeat(2) { assertThrows<DisplayNameRequiredException> { service.login(ANNA, code, null) } }

        assertEquals(0, users.count())
        assertEquals("Anna", service.login(ANNA, code, "Anna").user.displayName)
    }

    @Test
    fun `a code works once`() {
        val code = requestCode()
        service.login(ANNA, code, "Anna")

        assertRejected(code)
        assertNull(loginCodes.findByEmail(ANNA))
    }

    @Test
    fun `after five wrong guesses the right code is rejected too`() {
        val code = requestCode()

        repeat(5) { assertRejected(wrong(code)) }

        assertRejected(code)
        assertEquals(0, users.count())
    }

    @Test
    fun `a new code replaces the old one and allows new guesses`() {
        val old = requestCode()
        repeat(5) { assertRejected(wrong(old)) }

        var new = requestCode()
        // One time in a million they're the same
        while (new == old) new = requestCode()

        assertRejected(old)
        service.login(ANNA, new, "Anna")
    }

    @Test
    fun `a request over the limit sends nothing and keeps the last code usable`() {
        val code = requestCode()
        every { rateLimiter.count(ANNA) } throws TooManyLoginCodesException(Duration.ofMinutes(1))

        assertThrows<TooManyLoginCodesException> { service.requestCode("Anna@Example.com") }

        assertEquals(code, inbox.codeFor(ANNA))
        service.login(ANNA, code, "Anna")
    }

    @Test
    fun `an expired code is rejected`() {
        val code = requestCode()
        expireAnnasCode()

        assertRejected(code)
    }

    @Test
    fun `a code only works for its own email`() {
        val code = requestCode(ANNA)
        requestCode(BOB)
        // Bob's row with Anna's hash, as if someone copied it in the database
        jdbc.update(
            """
            UPDATE user_service.login_codes
            SET hashed_code = (SELECT hashed_code FROM user_service.login_codes WHERE email = ?) WHERE email = ?
            """,
            ANNA, BOB,
        )

        assertThrows<InvalidLoginCodeException> { service.login(BOB, code, "Bob") }
    }

    @Test
    fun `simultaneous wrong guesses are all counted`() {
        val code = requestCode()

        val results = simultaneously(4) { service.login(ANNA, wrong(code), "Anna") }

        assertTrue(results.all { it.exceptionOrNull() is InvalidLoginCodeException }, "got $results")
        assertEquals(1, loginCodes.findByEmail(ANNA)?.attemptsLeft)
    }

    @Test
    fun `simultaneous logins with the same code create one account and one session`() {
        val code = requestCode()

        val results = simultaneously(8) { service.login(ANNA, code, "Anna") }

        assertEquals(1, results.count { it.isSuccess })
        val failures = results.mapNotNull { it.exceptionOrNull() }
        assertTrue(failures.all { it is InvalidLoginCodeException }, "failed with $failures")
        assertEquals(1, users.count())
        assertEquals(1, sessions.count())
    }

    @Test
    fun `the cleanup deletes only expired codes`() {
        requestCode(ANNA)
        requestCode(BOB)
        expireAnnasCode()

        service.deleteExpiredCodes()

        assertNull(loginCodes.findByEmail(ANNA))
        assertNotNull(loginCodes.findByEmail(BOB))
    }

    private fun requestCode(email: String = ANNA): String {
        service.requestCode(email)
        return inbox.codeFor(email.lowercase())
    }

    private fun signUp(): AuthenticatedUser = service.login(ANNA, requestCode(), "Anna")

    private fun outboxSize(): Int? = jdbc.queryForObject("SELECT count(*) FROM common.outbox", Int::class.java)

    private fun assertRejected(code: String) {
        assertThrows<InvalidLoginCodeException> { service.login(ANNA, code, "Anna") }
    }

    private fun wrong(code: String) = if (code == "000000") "000001" else "000000"

    private fun expireAnnasCode() =
        jdbc.update("UPDATE user_service.login_codes SET expires_at = now() - interval '1 second' WHERE email = ?", ANNA)

    private fun <T> simultaneously(requests: Int, block: () -> T): List<Result<T>> {
        val everyoneIsReady = CyclicBarrier(requests)
        return Executors.newFixedThreadPool(requests).use { executor ->
            val calls = List(requests) {
                Callable {
                    everyoneIsReady.await(30, TimeUnit.SECONDS)
                    runCatching(block)
                }
            }
            executor.invokeAll(calls).map { it.get() }
        }
    }

    private companion object {
        const val ANNA = "anna@example.com"
        const val BOB = "bob@example.com"
    }
}
