package se.oscarb.flowlist.user.service

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import se.oscarb.flowlist.common.domain.events.UserEvent
import se.oscarb.flowlist.common.infra.messaging.EventPublisher
import se.oscarb.flowlist.user.domain.AuthenticatedUser
import se.oscarb.flowlist.user.domain.DisplayNameRequiredException
import se.oscarb.flowlist.user.domain.InvalidLoginCodeException
import se.oscarb.flowlist.user.domain.LoginCodeSender
import se.oscarb.flowlist.user.domain.LoginCodesUnavailableException
import se.oscarb.flowlist.user.domain.TooManyLoginCodesException
import se.oscarb.flowlist.user.domain.User
import se.oscarb.flowlist.user.domain.normalizeEmail
import se.oscarb.flowlist.user.infra.database.entities.UserEntity
import se.oscarb.flowlist.user.infra.database.mappers.toUser
import se.oscarb.flowlist.user.infra.database.repositories.LoginCodeRepository
import se.oscarb.flowlist.user.infra.database.repositories.UserRepository
import se.oscarb.flowlist.user.infra.ratelimit.LoginCodeRateLimiter
import se.oscarb.flowlist.user.infra.security.LoginCodeGenerator
import java.security.MessageDigest
import java.time.Instant

/** Login and sign-up in one: whoever can read the email's inbox gets in (ADR-026). */
@Service
@EnableConfigurationProperties(LoginCodeProperties::class)
class LoginService(
    private val users: UserRepository,
    private val loginCodes: LoginCodeRepository,
    private val loginCodeGenerator: LoginCodeGenerator,
    private val loginCodeSender: LoginCodeSender,
    private val rateLimiter: LoginCodeRateLimiter,
    private val sessionService: SessionService,
    private val events: EventPublisher,
    private val properties: LoginCodeProperties,
) {

    /**
     * Sends a new code, which replaces an earlier one. Never looks for an account, so it can't
     * reveal whether there is one.
     *
     * Not @Transactional: the code must be saved before it's sent, and sending can be slow.
     *
     * @throws TooManyLoginCodesException if the email has had too many codes. The last one still works.
     * @throws LoginCodesUnavailableException if codes can't be counted or sent right now. A failed
     * one still counts, or an outage would give an attacker endless new codes to guess.
     */
    fun requestCode(email: String) {
        val normalizedEmail = normalizeEmail(email)
        // First, so that a blocked request doesn't replace a code that still works
        rateLimiter.count(normalizedEmail)
        val code = loginCodeGenerator.generate()

        loginCodes.replace(
            email = normalizedEmail,
            hashedCode = loginCodeGenerator.hash(normalizedEmail, code),
            attempts = MAX_ATTEMPTS,
            expiresAt = Instant.now() + properties.lifetime,
        )
        loginCodeSender.send(normalizedEmail, code, properties.lifetime)
    }

    /**
     * Exchanges a code for a session, and creates the account if the email is new. [displayName] is
     * only used for a new account.
     *
     * noRollbackFor: a wrong guess must stay counted although the request fails. A caller with its
     * own transaction would roll it back anyway, so don't call this from one.
     *
     * @throws InvalidLoginCodeException if the code is wrong, used, expired or blocked
     * @throws DisplayNameRequiredException if the code is right but a new account needs a name. This
     * does roll back, so the same code can be sent again with the name.
     */
    @Transactional(noRollbackFor = [InvalidLoginCodeException::class])
    fun login(email: String, code: String, displayName: String?): AuthenticatedUser {
        val normalizedEmail = normalizeEmail(email)

        // Before looking at the code, or simultaneous guesses could all pass the limit
        val mayGuess = loginCodes.useAttempt(normalizedEmail, Instant.now()) == 1
        if (!mayGuess) throw InvalidLoginCodeException()

        val expected = loginCodes.findByEmail(normalizedEmail)?.hashedCode
        // isEqual takes the same time wherever the first difference is
        if (!MessageDigest.isEqual(expected, loginCodeGenerator.hash(normalizedEmail, code))) {
            throw InvalidLoginCodeException()
        }

        // No race for the email: the code's row is locked, so only one login per email gets here at a time
        val user = users.findByEmail(normalizedEmail)?.toUser()
            ?: createUser(normalizedEmail, displayName?.trim() ?: throw DisplayNameRequiredException())

        loginCodes.delete(normalizedEmail)
        return sessionService.startSession(user)
    }

    private fun createUser(email: String, displayName: String): User {
        val user = users.save(UserEntity(email, displayName)).toUser()
        // In the same transaction as the account: other modules hear about it exactly when it's saved
        events.publish(UserEvent.Created(user.id.value, user.displayName))
        return user
    }

    /** Expired codes are rejected anyway; this removes the emails of people who never signed up. */
    @Scheduled(cron = "0 0 * * * *")
    fun deleteExpiredCodes() {
        loginCodes.deleteExpired(Instant.now())
    }

    private companion object {
        /** With a million codes, five guesses give a 1 in 200,000 chance. */
        const val MAX_ATTEMPTS = 5
    }
}
