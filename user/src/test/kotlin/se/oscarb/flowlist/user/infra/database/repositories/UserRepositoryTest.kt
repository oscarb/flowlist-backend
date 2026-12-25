package se.oscarb.flowlist.user.infra.database.repositories

import jakarta.persistence.EntityManager
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.context.annotation.Import
import org.springframework.dao.DataIntegrityViolationException
import se.oscarb.flowlist.common.domain.UserId
import se.oscarb.flowlist.common.testing.PostgresTestConfiguration
import se.oscarb.flowlist.user.domain.User
import se.oscarb.flowlist.user.infra.database.entities.UserEntity
import se.oscarb.flowlist.user.infra.database.mappers.toUser
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@DataJpaTest
@Import(PostgresTestConfiguration::class)
class UserRepositoryTest(
    @Autowired private val users: UserRepository,
    @Autowired private val entityManager: EntityManager,
) {

    @Test
    fun `a saved user is found by email and maps to the domain model`() {
        val saved = users.saveAndFlush(user(email = "anna@example.com", displayName = "Anna"))
        users.saveAndFlush(user(email = "bob@example.com", displayName = "Bob"))
        // Forget the saved objects, so the query builds the entity from the row
        entityManager.clear()

        val found = users.findByEmail("anna@example.com")?.toUser()

        val expected = User(
            id = UserId(assertNotNull(saved.id)),
            displayName = "Anna",
            email = "anna@example.com",
            hasEmailVerified = false,
        )
        assertEquals(expected, found)
    }

    @Test
    fun `an unknown email gives null`() {
        assertNull(users.findByEmail("nobody@example.com"))
    }

    @Test
    fun `a duplicate email surfaces as Spring's DataIntegrityViolationException`() {
        users.saveAndFlush(user(email = "anna@example.com"))

        assertThrows<DataIntegrityViolationException> {
            users.saveAndFlush(user(email = "anna@example.com"))
        }
    }

    @Test
    fun `an unsaved user can't be mapped`() {
        assertThrows<IllegalStateException> { user(email = "anna@example.com").toUser() }
    }

    private fun user(email: String, displayName: String = "Anna") =
        UserEntity(email = email, displayName = displayName, hashedPassword = "not-a-real-hash")
}
