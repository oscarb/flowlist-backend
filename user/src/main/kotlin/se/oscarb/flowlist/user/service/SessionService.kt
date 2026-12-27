package se.oscarb.flowlist.user.service

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import se.oscarb.flowlist.common.infra.security.JwtService
import se.oscarb.flowlist.user.domain.AuthenticatedUser
import se.oscarb.flowlist.user.domain.User
import se.oscarb.flowlist.user.infra.database.entities.RefreshTokenEntity
import se.oscarb.flowlist.user.infra.database.entities.SessionEntity
import se.oscarb.flowlist.user.infra.database.repositories.RefreshTokenRepository
import se.oscarb.flowlist.user.infra.database.repositories.SessionRepository
import se.oscarb.flowlist.user.infra.security.RefreshTokenGenerator
import java.time.Instant

/** Issues tokens. Knows nothing about passwords, so other ways to log in can use it too. */
@Service
@EnableConfigurationProperties(SessionProperties::class)
class SessionService(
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
}
