package se.oscarb.flowlist.common.domain.events

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class UserEventTest {

    private val userId = UUID.randomUUID()

    // Queues are bound to these names, so changing one silently stops delivery
    @Test
    fun `created is sent to the user exchange as user_created`() {
        val event = UserEvent.Created(userId, "Anna")

        assertEquals("user", event.exchange)
        assertEquals("user.created", event.routingKey)
    }

    @Test
    fun `two events about the same user have different ids`() {
        assertNotEquals(
            UserEvent.Created(userId, "Anna").eventId,
            UserEvent.Created(userId, "Anna").eventId,
        )
    }
}
