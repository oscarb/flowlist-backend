package se.oscarb.flowlist.user.service

import io.mockk.clearMocks
import io.mockk.every
import io.mockk.spyk
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import se.oscarb.flowlist.common.infra.security.JwtService
import se.oscarb.flowlist.common.testing.PostgresTestConfiguration
import se.oscarb.flowlist.user.domain.InvalidRefreshTokenException
import se.oscarb.flowlist.user.domain.User
import se.oscarb.flowlist.user.infra.database.entities.RefreshTokenEntity
import se.oscarb.flowlist.user.infra.database.entities.SessionEntity
import se.oscarb.flowlist.user.infra.database.entities.UserEntity
import se.oscarb.flowlist.user.infra.database.mappers.toUser
import se.oscarb.flowlist.user.infra.database.repositories.RefreshTokenRepository
import se.oscarb.flowlist.user.infra.database.repositories.SessionRepository
import se.oscarb.flowlist.user.infra.database.repositories.UserRepository
import se.oscarb.flowlist.user.infra.security.RefreshTokenGenerator
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Sessions against real Postgres, without the transaction @DataJpaTest puts around each test:
 * it would hide whether the service has its own.
 */
@DataJpaTest(
    properties = [
        "flowlist.jwt.secret=0000000000000000000000000000000000000000000000000000000000000000",
        "flowlist.jwt.access-token-lifetime=15m",
        "flowlist.session.refresh-token-lifetime=30d",
    ],
)
@Import(PostgresTestConfiguration::class, SessionService::class, JwtService::class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SessionServiceDatabaseTest(
    @Autowired private val service: SessionService,
    @Autowired private val jwtService: JwtService,
    @Autowired private val generator: RefreshTokenGenerator,
    @Autowired private val users: UserRepository,
    @Autowired private val sessions: SessionRepository,
    @Autowired private val refreshTokens: RefreshTokenRepository,
) {

    @TestConfiguration(proxyBeanMethods = false)
    class Spies {
        /** Real, unless a test overrides an answer. */
        @Bean
        fun refreshTokenGenerator() = spyk(RefreshTokenGenerator())
    }

    @AfterEach
    fun cleanUp() {
        clearMocks(generator)
        // The database deletes their sessions and tokens too
        users.deleteAll()
    }

    @Test
    fun `a new session has a valid access token and an unused refresh token for 30 days`() {
        val user = saveUser()

        val [loggedInUser, accessToken, refreshToken] = service.startSession(user)

        assertEquals(user, loggedInUser)
        assertEquals(user.id, jwtService.userIdFrom(accessToken))
        val stored = assertNotNull(refreshTokens.findByHashedToken(generator.hash(refreshToken)))
        assertEquals(user.id.value, stored.session.userId)
        assertNull(stored.session.revokedAt)
        assertNull(stored.usedAt)
        val remaining = Duration.between(Instant.now(), stored.expiresAt)
        assertTrue(remaining in Duration.ofDays(30).minusMinutes(1)..Duration.ofDays(30), "expires in $remaining")
    }

    @Test
    fun `every login is its own session`() {
        val user = saveUser()

        val phone = service.startSession(user)
        val laptop = service.startSession(user)

        assertNotEquals(phone.refreshToken, laptop.refreshToken)
        assertEquals(2, sessions.count())
    }

    @Test
    fun `no session is left behind when its token can't be saved`() {
        val user = saveUser()
        // Not the size of a SHA-256 hash, so the database rejects it
        every { generator.hash(any()) } returns ByteArray(31)

        assertThrows<DataIntegrityViolationException> { service.startSession(user) }

        assertEquals(0, sessions.count())
    }

    @Test
    fun `a refresh gives new tokens in the same session`() {
        val user = saveUser()
        val old = service.startSession(user)

        val [refreshedUser, accessToken, refreshToken] = service.refresh(old.refreshToken)

        assertEquals(user, refreshedUser)
        assertEquals(user.id, jwtService.userIdFrom(accessToken))
        assertNotEquals(old.refreshToken, refreshToken)
        assertEquals(1, sessions.count())
        assertNotNull(find(old.refreshToken).usedAt)
        // The new one works too
        service.refresh(refreshToken)
    }

    @Test
    fun `using a token twice revokes its session, including the newer token`() {
        val user = saveUser()
        val old = service.startSession(user)
        val laptop = service.startSession(user)
        val new = service.refresh(old.refreshToken)

        assertRejected(old.refreshToken)

        assertNotNull(find(old.refreshToken).session.revokedAt)
        assertRejected(new.refreshToken)
        // Other sessions of the same user keep working
        service.refresh(laptop.refreshToken)
    }

    @Test
    fun `only one of several simultaneous refreshes succeeds`() {
        val token = service.startSession(saveUser()).refreshToken
        val requests = 8
        val everyoneIsReady = CyclicBarrier(requests)
        // Hashing comes right before the lookup, so all of them look the token up at the same time
        every { generator.hash(token) } answers {
            everyoneIsReady.await(30, TimeUnit.SECONDS)
            callOriginal()
        }

        val results = Executors.newFixedThreadPool(requests).use { executor ->
            executor.invokeAll(List(requests) { Callable { runCatching { service.refresh(token) } } })
                .map { it.get() }
        }

        assertEquals(1, results.count { it.isSuccess })
        val failures = results.mapNotNull { it.exceptionOrNull() }
        assertTrue(failures.all { it is InvalidRefreshTokenException }, "failed with $failures")
        assertNotNull(sessions.findAll().single().revokedAt)
    }

    @Test
    fun `an expired and an unknown token are rejected`() {
        val session = sessions.save(SessionEntity(saveUser().id.value))
        val expired = generator.generate()
        refreshTokens.save(RefreshTokenEntity(session, generator.hash(expired), Instant.now().minusSeconds(1)))

        assertRejected(expired)
        assertRejected("unknown")
    }

    @Test
    fun `logout ends only that session`() {
        val user = saveUser()
        val phone = service.startSession(user)
        val laptop = service.startSession(user)

        service.logout(phone.refreshToken)

        assertRejected(phone.refreshToken)
        service.refresh(laptop.refreshToken)
    }

    @Test
    fun `logout with a used token also ends the session`() {
        val old = service.startSession(saveUser())
        val new = service.refresh(old.refreshToken)

        service.logout(old.refreshToken)

        assertRejected(new.refreshToken)
    }

    @Test
    fun `logging out again or with an unknown token does nothing`() {
        val token = service.startSession(saveUser()).refreshToken
        service.logout(token)
        val revokedAt = find(token).session.revokedAt

        service.logout(token)
        service.logout("unknown")

        assertEquals(revokedAt, find(token).session.revokedAt)
    }

    private fun assertRejected(refreshToken: String) {
        assertThrows<InvalidRefreshTokenException> { service.refresh(refreshToken) }
    }

    private fun find(refreshToken: String): RefreshTokenEntity =
        assertNotNull(refreshTokens.findByHashedToken(generator.hash(refreshToken)))

    private fun saveUser(): User =
        users.save(UserEntity("anna@example.com", "Anna", "not-a-real-hash", hasEmailVerified = true)).toUser()
}
