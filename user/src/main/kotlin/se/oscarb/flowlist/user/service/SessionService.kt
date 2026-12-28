package se.oscarb.flowlist.user.service

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import se.oscarb.flowlist.common.infra.security.JwtService
import se.oscarb.flowlist.user.domain.AuthenticatedUser
import se.oscarb.flowlist.user.domain.InvalidRefreshTokenException
import se.oscarb.flowlist.user.domain.User
import se.oscarb.flowlist.user.infra.database.entities.RefreshTokenEntity
import se.oscarb.flowlist.user.infra.database.entities.SessionEntity
import se.oscarb.flowlist.user.infra.database.mappers.toUser
import se.oscarb.flowlist.user.infra.database.repositories.RefreshTokenRepository
import se.oscarb.flowlist.user.infra.database.repositories.SessionRepository
import se.oscarb.flowlist.user.infra.database.repositories.UserRepository
import se.oscarb.flowlist.user.infra.security.RefreshTokenGenerator
import java.time.Instant

/** Issues, renews and revokes tokens. Knows nothing about login codes, so other ways to log in can use it too. */
@Service
@EnableConfigurationProperties(SessionProperties::class)
class SessionService(
    private val users: UserRepository,
    private val sessions: SessionRepository,
    private val refreshTokens: RefreshTokenRepository,
    private val refreshTokenGenerator: RefreshTokenGenerator,
    private val jwtService: JwtService,
    private val properties: SessionProperties,
) {

    /** Logs [user] in on one device. The caller must already have checked who they are. */
    @Transactional
    fun startSession(user: User): AuthenticatedUser {
        val session = sessions.save(SessionEntity(user.id.value))
        return issueTokens(session, user)
    }

    /**
     * Exchanges a refresh token for new tokens in the same session. A token that was already used
     * has leaked, and whoever holds the newer one may be the thief, so that revokes the session.
     *
     * noRollbackFor: the revocation must be saved although the request fails. A caller with its
     * own transaction would roll it back anyway, so don't call this from one.
     *
     * @throws InvalidRefreshTokenException if the token is unknown, used, expired or revoked
     */
    @Transactional(noRollbackFor = [InvalidRefreshTokenException::class])
    fun refresh(refreshToken: String): AuthenticatedUser {
        val token = findToken(refreshToken) ?: throw InvalidRefreshTokenException()
        val session = token.session
        val now = Instant.now()

        // Not `token.usedAt`: another request can use the token after it was loaded
        val isFirstUse = refreshTokens.markAsUsed(checkNotNull(token.id), now) == 1
        if (!isFirstUse) {
            val newlyRevoked = sessions.revoke(checkNotNull(session.id), now) == 1
            if (newlyRevoked) log.warn("Refresh token used twice, revoked session {}", session.id)
            throw InvalidRefreshTokenException()
        }
        if (session.revokedAt != null || token.expiresAt <= now) throw InvalidRefreshTokenException()

        // Only missing if the account was deleted a moment ago
        val user = users.findByIdOrNull(session.userId) ?: throw InvalidRefreshTokenException()
        return issueTokens(session, user.toUser())
    }

    /**
     * Ends the session, also when the token is used or expired: if a thief refreshed first, the
     * owner only has a used one. Access tokens keep working until they expire (ADR-021).
     */
    @Transactional
    fun logout(refreshToken: String) {
        val token = findToken(refreshToken) ?: return
        sessions.revoke(checkNotNull(token.session.id), Instant.now())
    }

    private fun findToken(refreshToken: String): RefreshTokenEntity? =
        refreshTokens.findByHashedToken(refreshTokenGenerator.hash(refreshToken))

    private fun issueTokens(session: SessionEntity, user: User): AuthenticatedUser {
        val refreshToken = refreshTokenGenerator.generate()
        refreshTokens.save(
            RefreshTokenEntity(
                session = session,
                hashedToken = refreshTokenGenerator.hash(refreshToken),
                expiresAt = Instant.now() + properties.refreshTokenLifetime,
            ),
        )

        return AuthenticatedUser(user, jwtService.createAccessToken(user.id), refreshToken)
    }

    private companion object {
        val log: Logger = LoggerFactory.getLogger(SessionService::class.java)
    }
}
