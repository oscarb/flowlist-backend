package se.oscarb.flowlist.user.infra.security

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PasswordHasherTest {

    private val hasher = PasswordHasher()

    @Test
    fun `only the right password matches its hash`() {
        val hash = hasher.hash("correct horse")

        assertTrue(hasher.matches("correct horse", hash))
        assertFalse(hasher.matches("Correct horse", hash))
    }

    @Test
    fun `the same password gets a new salt and hash every time`() {
        val first = hasher.hash("correct horse")
        val second = hasher.hash("correct horse")

        assertNotEquals(first, second)
        assertTrue(hasher.matches("correct horse", first))
        assertTrue(hasher.matches("correct horse", second))
    }

    @Test
    fun `hashes use Argon2id with OWASP's minimum cost`() {
        val settings = hasher.hash("correct horse").split("$").take(4)

        assertEquals(listOf("", "argon2id", "v=19", "m=19456,t=2,p=1"), settings)
    }

    @Test
    fun `a hash made with a lower cost still matches`() {
        val oldHash = Argon2PasswordEncoder(16, 32, 1, 4096, 1).encode("correct horse")!!

        assertTrue(hasher.matches("correct horse", oldHash))
    }

    @Test
    fun `long passwords are compared in full`() {
        val long = "å".repeat(100)

        assertFalse(hasher.matches(long + "b", hasher.hash(long + "a")))
    }

    @Test
    fun `both Unicode forms of a letter are the same password`() {
        val composed = "bl\u00e5b\u00e4r"
        val decomposed = "bla\u030aba\u0308r"

        assertTrue(hasher.matches(decomposed, hasher.hash(composed)))
        assertTrue(hasher.matches(composed, hasher.hash(decomposed)))
    }

    @Test
    fun `something that isn't an Argon2 hash never matches`() {
        assertFalse(hasher.matches("correct horse", "correct horse"))
    }
}
