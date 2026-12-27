package se.oscarb.flowlist.user.service

import org.springframework.stereotype.Service
import se.oscarb.flowlist.user.domain.AuthenticatedUser
import se.oscarb.flowlist.user.domain.InvalidCredentialsException
import se.oscarb.flowlist.user.domain.normalizeEmail
import se.oscarb.flowlist.user.infra.database.mappers.toUser
import se.oscarb.flowlist.user.infra.database.repositories.UserRepository
import se.oscarb.flowlist.user.infra.security.PasswordHasher

/** Login with email and password. */
@Service
class LoginService(
    private val users: UserRepository,
    private val passwordHasher: PasswordHasher,
    private val sessionService: SessionService,
) {

    /** Compared against when the email is unknown, so that takes as long as a wrong password. */
    private val dummyHash = passwordHasher.hash("no account has this password")

    /**
     * Not @Transactional: checking the password is slow, and would hold a database connection meanwhile.
     *
     * @throws InvalidCredentialsException for an unknown email, a wrong password or an unverified email
     */
    fun login(email: String, password: String): AuthenticatedUser {
        val user = users.findByEmail(normalizeEmail(email))

        // Always runs, before any other check: returning early would reveal the reason by response time
        val passwordMatches = passwordHasher.matches(password, user?.hashedPassword ?: dummyHash)

        if (user == null || !passwordMatches || !user.hasEmailVerified) throw InvalidCredentialsException()

        return sessionService.startSession(user.toUser())
    }
}
