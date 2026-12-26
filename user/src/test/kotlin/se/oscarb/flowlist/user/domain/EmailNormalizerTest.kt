package se.oscarb.flowlist.user.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class EmailNormalizerTest {

    @Test
    fun `emails are lowercased`() {
        assertEquals("anna@example.com", normalizeEmail("Anna@Example.COM"))
    }
}
