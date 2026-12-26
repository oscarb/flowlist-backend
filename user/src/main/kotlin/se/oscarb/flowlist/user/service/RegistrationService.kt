package se.oscarb.flowlist.user.service

import org.hibernate.exception.ConstraintViolationException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import se.oscarb.flowlist.user.domain.normalizeEmail
import se.oscarb.flowlist.user.infra.database.entities.UserEntity
import se.oscarb.flowlist.user.infra.database.repositories.UserRepository
import se.oscarb.flowlist.user.infra.security.PasswordHasher

@Service
class RegistrationService(
    private val users: UserRepository,
    private val passwordHasher: PasswordHasher,
) {

    /**
     * Creates an account, or does nothing if the email already has one. The caller can't tell
     * which, so the API can't reveal who has an account.
     *
     * Not @Transactional, and callers must not open a transaction either: the INSERT would then
     * wait until commit, after the catch below.
     */
    fun register(email: String, displayName: String, password: String) {
        // Before the lookup: hashing is slow, so skipping it would reveal a taken email by response time
        val hashedPassword = passwordHasher.hash(password)

        val normalizedEmail = normalizeEmail(email)
        if (users.findByEmail(normalizedEmail) != null) return

        val user = UserEntity(
            email = normalizedEmail,
            displayName = displayName.trim(),
            hashedPassword = hashedPassword,
        )
        try {
            users.save(user)
        } catch (e: DataIntegrityViolationException) {
            // Another request took the email after the lookup. Anything else is a bug.
            if (!e.isEmailTaken()) throw e
        }
    }

    private fun DataIntegrityViolationException.isEmailTaken(): Boolean =
        (cause as? ConstraintViolationException)?.constraintName == EMAIL_UNIQUE_CONSTRAINT

    private companion object {
        /** Named in the migration that creates the users table. */
        const val EMAIL_UNIQUE_CONSTRAINT = "users_email_key"
    }
}
