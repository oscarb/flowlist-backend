package se.oscarb.flowlist

import org.junit.jupiter.api.Test
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import se.oscarb.flowlist.common.domain.events.UserEvent
import java.util.UUID
import kotlin.test.assertEquals

/** The exchanges, queues and bindings the modules declare, in a real RabbitMQ. */
@SpringBootTest
@Import(TestcontainersConfiguration::class)
class EventRoutingTest(@Autowired private val rabbit: RabbitTemplate) {

    @Test
    fun `only user_created reaches the notification queue`() {
        val other = UserEvent.Created(UUID.randomUUID(), "Other")
        val created = UserEvent.Created(UUID.randomUUID(), "Anna")

        rabbit.convertAndSend(other.exchange, "user.something-else", other)
        rabbit.convertAndSend(created.exchange, created.routingKey, created)

        // Sent first, so it would also arrive first
        assertEquals(listOf(created), rabbit.receiveAll(listOf(created), unexpected = listOf(other)))
    }
}
