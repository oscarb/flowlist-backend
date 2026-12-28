package se.oscarb.flowlist.user.infra.security

import org.springframework.stereotype.Component
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** Creates refresh tokens and the hashes they're stored and looked up by (ADR-021). */
@Component
class RefreshTokenGenerator {

    private val random = SecureRandom()

    /** A new raw token. Goes to the client once; never store or log it. */
    fun generate(): String {
        val bytes = ByteArray(TOKEN_BYTES).also(random::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    /**
     * SHA-256 without a key or salt, unlike login codes: a random token can't be guessed, so a slow hash
     * adds nothing, and the same token must always give the same hash to be found.
     */
    fun hash(rawToken: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(rawToken.encodeToByteArray())

    private companion object {
        const val TOKEN_BYTES = 32
    }
}
