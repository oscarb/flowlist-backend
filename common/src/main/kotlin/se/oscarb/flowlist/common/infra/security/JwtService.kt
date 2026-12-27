package se.oscarb.flowlist.common.infra.security

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.JwtException
import org.springframework.security.oauth2.jwt.JwtTimestampValidator
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.stereotype.Component
import se.oscarb.flowlist.common.domain.UserId
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * Creates and verifies access tokens (ADR-021). In `common` because `user` issues them
 * and other modules verify them. Refresh tokens are random strings, not JWTs.
 */
@Component
@EnableConfigurationProperties(JwtProperties::class)
class JwtService(private val properties: JwtProperties) {

    private val encoder = NimbusJwtEncoder.withSecretKey(properties.key)
        .algorithm(MacAlgorithm.HS256)
        .build()

    // Only accepts HS256, whatever algorithm the token's own header claims
    private val decoder = NimbusJwtDecoder.withSecretKey(properties.key)
        .macAlgorithm(MacAlgorithm.HS256)
        .build()
        .apply {
            // Spring accepts tokens up to 60 s after they expire, for servers with different clocks.
            // Here the same server signs and verifies. A token without an expiry is rejected too.
            setJwtValidator(JwtTimestampValidator(Duration.ZERO).apply { setAllowEmptyExpiryClaim(false) })
        }

    /** The token is signed, not encrypted: whoever holds it can read the claims. */
    fun createAccessToken(userId: UserId): String {
        val now = Instant.now()
        val claims = JwtClaimsSet.builder()
            .subject(userId.value.toString())
            .issuedAt(now)
            .expiresAt(now + properties.accessTokenLifetime)
            .build()
        val header = JwsHeader.with(MacAlgorithm.HS256).build()
        return encoder.encode(JwtEncoderParameters.from(header, claims)).tokenValue
    }

    /** The user the token was issued to, or null if it's expired, tampered with or not one of ours. */
    fun userIdFrom(token: String): UserId? {
        val subject = try {
            decoder.decode(token).subject
        } catch (_: JwtException) {
            null
        } ?: return null

        return try {
            UserId(UUID.fromString(subject))
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
