package se.oscarb.flowlist

import jakarta.persistence.EntityManager
import org.hibernate.exception.ConstraintViolationException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.transaction.annotation.Transactional
import se.oscarb.flowlist.user.infra.database.entities.UserEntity
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** The users table and its entity against real Postgres. Each test rolls back. */
@SpringBootTest
@Import(TestcontainersConfiguration::class)
@Transactional
class UserEntityTest(
    @Autowired private val entityManager: EntityManager,
) {

    @Test
    fun `saving a user generates a version 7 id and timestamps`() {
        val saved = save(email = "anna@example.com")
        // Forget the saved object, so find() reads the row instead of returning the same instance
        entityManager.clear()

        val found = assertNotNull(entityManager.find(UserEntity::class.java, saved.id))
        assertEquals(7, found.id?.version())
        assertEquals("anna@example.com", found.email)
        assertEquals(false, found.hasEmailVerified)
        assertNotNull(found.createdAt)
        assertNotNull(found.updatedAt)
    }

    @Test
    fun `two users can share a display name`() {
        save(email = "anna@example.com", displayName = "Anna")
        save(email = "anna.other@example.com", displayName = "Anna")
    }

    @Test
    fun `a duplicate email is rejected`() {
        save(email = "anna@example.com")

        val error = assertThrows<ConstraintViolationException> { save(email = "anna@example.com") }
        assertEquals("users_email_key", error.constraintName)
    }

    @Test
    fun `an email with uppercase letters is rejected`() {
        val error = assertThrows<ConstraintViolationException> { save(email = "Anna@example.com") }
        assertEquals("users_email_lowercase_check", error.constraintName)
    }

    /** Flushes, so the INSERT and its constraint errors happen here and not at commit. */
    private fun save(email: String, displayName: String = "Anna"): UserEntity {
        val user = UserEntity(email = email, displayName = displayName, hashedPassword = "not-a-real-hash")
        entityManager.persist(user)
        entityManager.flush()
        return user
    }
}
