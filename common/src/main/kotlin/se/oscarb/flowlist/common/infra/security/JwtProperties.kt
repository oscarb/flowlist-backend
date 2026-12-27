package se.oscarb.flowlist.common.infra.security

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration
import java.util.HexFormat
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * Settings under `flowlist.jwt`. A bad value fails the startup.
 *
 * Not a data class: its `toString()` would print the secret.
 */
@ConfigurationProperties("flowlist.jwt")
class JwtProperties(
    secret: String,
    val accessTokenLifetime: Duration,
) {
    /** Signs and verifies the tokens. Decoded from the secret, which is hex from `openssl rand -hex 32`. */
    val key: SecretKey

    init {
        val bytes = try {
            HexFormat.of().parseHex(secret)
        } catch (_: IllegalArgumentException) {
            // Without the cause: its message can contain characters of the secret
            throw IllegalArgumentException("flowlist.jwt.secret (JWT_SECRET) is not set or not hex")
        }
        require(bytes.size >= MIN_KEY_BYTES) {
            "flowlist.jwt.secret (JWT_SECRET) must be at least $MIN_KEY_BYTES bytes, but is ${bytes.size}"
        }
        require(accessTokenLifetime.isPositive) { "flowlist.jwt.access-token-lifetime must be positive" }
        key = SecretKeySpec(bytes, "HmacSHA256")
    }

    private companion object {
        /** HS256 needs a key at least as long as its 256-bit output (RFC 7518). */
        const val MIN_KEY_BYTES = 32
    }
}
