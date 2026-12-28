package se.oscarb.flowlist.user.infra.security

import org.junit.jupiter.api.Test
import se.oscarb.flowlist.common.infra.security.JwtProperties
import java.time.Duration
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LoginCodeGeneratorTest {

    private val generator = generatorWithSecret("0".repeat(64))

    @Test
    fun `a code is always six digits, also with leading zeros`() {
        val codes = List(10_000) { generator.generate() }

        assertTrue(codes.all { it.matches(Regex("[0-9]{6}")) })
        assertTrue(codes.any { it.startsWith("0") })
    }

    @Test
    fun `the hash depends on the email, the code and the secret`() {
        val hash = generator.hash("anna@example.com", "012345")

        assertEquals(32, hash.size)
        assertContentEquals(hash, generator.hash("anna@example.com", "012345"))
        assertFalse(hash.contentEquals(generator.hash("bob@example.com", "012345")))
        assertFalse(hash.contentEquals(generator.hash("anna@example.com", "012346")))
        assertFalse(hash.contentEquals(generatorWithSecret("1".repeat(64)).hash("anna@example.com", "012345")))
    }

    private fun generatorWithSecret(secret: String) = LoginCodeGenerator(JwtProperties(secret, Duration.ofMinutes(15)))
}
