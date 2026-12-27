package se.oscarb.flowlist.user.infra.database.repositories

import jakarta.persistence.EntityManager
import org.hibernate.Hibernate
import org.hibernate.exception.ConstraintViolationException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.context.annotation.Import
import org.springframework.dao.DataIntegrityViolationException
import se.oscarb.flowlist.common.testing.PostgresTestConfiguration
import se.oscarb.flowlist.user.infra.database.entities.RefreshTokenEntity
import se.oscarb.flowlist.user.infra.database.entities.SessionEntity
import se.oscarb.flowlist.user.infra.database.entities.UserEntity
import java.time.Instant
import java.util.UUID
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sessions and refresh tokens against real Postgres. Each test rolls back. */
@DataJpaTest
@Import(PostgresTestConfiguration::class)
class RefreshTokenRepositoryTest(
    @Autowired private val users: UserRepository,
    @Autowired private val sessions: SessionRepository,
    @Autowired private val refreshTokens: RefreshTokenRepository,
    @Autowired private val entityManager: EntityManager,
) {

    @Test
    fun `a token is found by its hash, together with its session`() {
        val userId = saveUser()
        val session = saveSession(userId)
        // Whole seconds: Postgres stores microseconds, Instant can hold nanoseconds
        val expiresAt = Instant.parse("2027-01-26T12:00:00Z")
        saveToken(session, hash(1), expiresAt)
        saveToken(session, hash(2))
        entityManager.clear()

        val found = assertNotNull(refreshTokens.findByHashedToken(hash(1)))

        assertContentEquals(hash(1), found.hashedToken)
        assertEquals(expiresAt, found.expiresAt)
        assertNotNull(found.createdAt)
        assertNull(found.usedAt)
        assertTrue(Hibernate.isInitialized(found.session), "the session should come from the same query")
        assertEquals(session.id, found.session.id)
        assertEquals(userId, found.session.userId)
        assertNotNull(found.session.createdAt)
        assertNull(found.session.revokedAt)
    }

    @Test
    fun `an unknown hash gives null`() {
        assertNull(refreshTokens.findByHashedToken(hash(1)))
    }

    @Test
    fun `the same hash can't be stored twice`() {
        val session = saveSession(saveUser())
        saveToken(session, hash(1))

        val error = assertThrows<DataIntegrityViolationException> { saveToken(session, hash(1)) }
        assertEquals("refresh_tokens_hashed_token_key", error.constraintName)
    }

    @Test
    fun `a raw token instead of a hash is rejected`() {
        val session = saveSession(saveUser())
        val rawToken = "a".repeat(43).encodeToByteArray()

        val error = assertThrows<DataIntegrityViolationException> { saveToken(session, rawToken) }
        assertEquals("refresh_tokens_hashed_token_length_check", error.constraintName)
    }

    @Test
    fun `a session needs an existing user`() {
        val error = assertThrows<DataIntegrityViolationException> { saveSession(UUID.randomUUID()) }
        assertEquals("sessions_user_id_fkey", error.constraintName)
    }

    @Test
    fun `deleting a user deletes only their sessions and tokens`() {
        val anna = saveUser("anna@example.com")
        val bob = saveUser("bob@example.com")
        saveToken(saveSession(anna), hash(1))
        saveToken(saveSession(bob), hash(2))
        // Otherwise Hibernate still holds the rows that the database cascade removes
        entityManager.clear()

        users.deleteById(anna)
        users.flush()

        assertEquals(listOf(bob), sessions.findAll().map { it.userId })
        assertNull(refreshTokens.findByHashedToken(hash(1)))
        assertNotNull(refreshTokens.findByHashedToken(hash(2)))
    }

    private val DataIntegrityViolationException.constraintName: String?
        get() = (cause as? ConstraintViolationException)?.constraintName

    private fun saveUser(email: String = "anna@example.com"): UUID {
        val user = UserEntity(email = email, displayName = "Anna", hashedPassword = "not-a-real-hash")
        return assertNotNull(users.saveAndFlush(user).id)
    }

    private fun saveSession(userId: UUID): SessionEntity = sessions.saveAndFlush(SessionEntity(userId))

    private fun saveToken(
        session: SessionEntity,
        hashedToken: ByteArray,
        expiresAt: Instant = Instant.parse("2027-01-26T12:00:00Z"),
    ) {
        refreshTokens.saveAndFlush(RefreshTokenEntity(session, hashedToken, expiresAt))
    }

    /** 32 bytes, the size of a real hash; [seed] makes them differ. */
    private fun hash(seed: Byte) = ByteArray(32) { seed }
}
