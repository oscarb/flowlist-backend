package se.oscarb.flowlist.user.infra.security

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import org.springframework.stereotype.Component
import java.text.Normalizer

/**
 * Hashes passwords with Argon2id. The result is one string holding the cost settings, the salt
 * and the hash, so check a password with [matches]: calling [hash] again picks a new salt.
 */
@Component
class PasswordHasher {

    private val argon2 = Argon2PasswordEncoder(
        SALT_BYTES,
        HASH_BYTES,
        PARALLELISM,
        MEMORY_KIB,
        ITERATIONS,
    )

    fun hash(rawPassword: String): String =
        // Spring declares the result nullable, but it's only null for a null password
        checkNotNull(argon2.encode(normalize(rawPassword))) { "Argon2 returned no hash" }

    fun matches(rawPassword: String, hashedPassword: String): Boolean =
        argon2.matches(normalize(rawPassword), hashedPassword)

    /** "å" can be one code point or "a" plus a ring, depending on the device. Both must give the same hash. */
    private fun normalize(rawPassword: String): String = Normalizer.normalize(rawPassword, Normalizer.Form.NFC)

    private companion object {
        const val SALT_BYTES = 16
        const val HASH_BYTES = 32

        // OWASP's minimum for Argon2id. Spring's own defaults use less memory (16 MiB).
        // Safe to raise: existing hashes are checked with the settings stored next to them.
        const val MEMORY_KIB = 19 * 1024
        const val ITERATIONS = 2
        const val PARALLELISM = 1
    }
}
