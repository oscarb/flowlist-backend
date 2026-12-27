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
import se.oscarb.flowlist.user.domain.User
import se.oscarb.flowlist.user.infra.database.entities.UserEntity
import se.oscarb.flowlist.user.infra.database.mappers.toUser
import se.oscarb.flowlist.user.infra.database.repositories.RefreshTokenRepository
import se.oscarb.flowlist.user.infra.database.repositories.SessionRepository
import se.oscarb.flowlist.user.infra.database.repositories.UserRepository
import se.oscarb.flowlist.user.infra.security.RefreshTokenGenerator
import java.time.Duration
import java.time.Instant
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

    private fun saveUser(): User =
        users.save(UserEntity("anna@example.com", "Anna", "not-a-real-hash", hasEmailVerified = true)).toUser()
}
