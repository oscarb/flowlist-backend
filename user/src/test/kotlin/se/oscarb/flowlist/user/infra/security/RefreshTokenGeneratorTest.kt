package se.oscarb.flowlist.user.infra.security

import org.junit.jupiter.api.Test
import java.util.Base64
import java.util.HexFormat
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class RefreshTokenGeneratorTest {

    private val generator = RefreshTokenGenerator()

    @Test
    fun `a token is 32 bytes in unpadded base64url`() {
        val token = generator.generate()

        assertFalse(token.contains('='))
        assertEquals(32, Base64.getUrlDecoder().decode(token).size)
    }

    @Test
    fun `every token is different`() {
        val tokens = List(1_000) { generator.generate() }

        assertEquals(tokens.size, tokens.toSet().size)
    }

    @Test
    fun `the hash is SHA-256`() {
        // The published SHA-256 test vector for "abc"
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            HexFormat.of().formatHex(generator.hash("abc")),
        )
    }
}
