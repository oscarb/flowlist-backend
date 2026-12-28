package se.oscarb.flowlist.user.infra.security

import org.springframework.stereotype.Component
import se.oscarb.flowlist.common.infra.security.JwtProperties
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/** Creates login codes and the hashes they're stored and compared by (ADR-026). */
@Component
class LoginCodeGenerator(jwtProperties: JwtProperties) {

    private val random = SecureRandom()

    /** Derived from the JWT secret, so there's no second secret to manage and the two keys still differ. */
    private val key: SecretKey =
        SecretKeySpec(hmac(jwtProperties.key, "flowlist login code v1"), HMAC_ALGORITHM)

    /** Six digits, possibly with leading zeros. Goes to the user once; never store it. */
    fun generate(): String = random.nextInt(CODE_COUNT).toString().padStart(CODE_LENGTH, '0')

    /**
     * Keyed, unlike the hash of a refresh token: there are only a million codes, so anyone who read
     * a plain hash in the database could try them all.
     */
    fun hash(email: String, code: String): ByteArray = hmac(key, "$email:$code")

    private fun hmac(key: SecretKey, message: String): ByteArray =
        // A new Mac each time: it isn't thread-safe
        Mac.getInstance(HMAC_ALGORITHM).apply { init(key) }.doFinal(message.encodeToByteArray())

    private companion object {
        const val HMAC_ALGORITHM = "HmacSHA256"
        const val CODE_LENGTH = 6
        const val CODE_COUNT = 1_000_000
    }
}
