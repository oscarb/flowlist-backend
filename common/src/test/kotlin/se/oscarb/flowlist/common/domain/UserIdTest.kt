package se.oscarb.flowlist.common.domain

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class UserIdTest {

    private val uuid = "0b8f6f0e-6a52-4c39-9f0a-2f4c1d7e8a11"

    @Test
    fun `ids with the same UUID are equal`() {
        assertEquals(UserId(UUID.fromString(uuid)), UserId(UUID.fromString(uuid)))
    }

    @Test
    fun `ids with different UUIDs are not equal`() {
        assertNotEquals(UserId(UUID.fromString(uuid)), UserId(UUID.randomUUID()))
    }
}
