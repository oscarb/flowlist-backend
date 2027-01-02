package se.oscarb.flowlist

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.IllegalTransactionStateException
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.rabbitmq.RabbitMQContainer
import se.oscarb.flowlist.common.domain.events.UserEvent
import se.oscarb.flowlist.common.infra.messaging.EventPublisher
import se.oscarb.flowlist.common.infra.messaging.OutboxRelay
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.test.assertEquals

/** From publish() through Postgres to a real RabbitMQ. The relay also runs by itself, like in the app. */
@SpringBootTest
@Import(TestcontainersConfiguration::class)
class OutboxTest(
    @Autowired private val publisher: EventPublisher,
    @Autowired private val relay: OutboxRelay,
    @Autowired private val transaction: TransactionTemplate,
    @Autowired private val rabbit: RabbitTemplate,
    @Autowired private val rabbitContainer: RabbitMQContainer,
    @Autowired private val jdbc: JdbcTemplate,
) {

    @AfterEach
    fun emptyOutbox() {
        jdbc.update("DELETE FROM common.outbox")
    }

    @Test
    fun `a published event arrives unchanged and leaves the outbox`() {
        val event = event("Åsa")

        publish(event)

        assertEquals(listOf(event), receive(listOf(event)))
        awaitEmptyOutbox()
    }

    @Test
    fun `publishing without a transaction fails`() {
        assertThrows<IllegalTransactionStateException> { publisher.publish(event("Anna")) }
    }

    @Test
    fun `relays running at the same time send each event once`() {
        val events = List(300) { event("User $it") }
        transaction.executeWithoutResult { events.forEach(publisher::publish) }

        Executors.newFixedThreadPool(4).use { executor ->
            repeat(12) { executor.submit(relay::run) }
        }

        val received = receive(events)
        assertEquals(events.toSet(), received.toSet())
        assertEquals(events.size, received.size)
    }

    @Test
    fun `events published while RabbitMQ is down arrive when it's back`() {
        val event = event("Anna")

        rabbitmqctl("stop_app")
        try {
            publish(event)
            relay.run()
            assertEquals(1, outboxSize())
        } finally {
            // Other tests share this container
            rabbitmqctl("start_app")
        }

        assertEquals(listOf(event), receive(listOf(event)))
        awaitEmptyOutbox()
    }

    @Test
    fun `an event RabbitMQ refuses stays in the outbox`() {
        // Sending to an exchange that doesn't exist looks fine: only the missing confirm reveals it
        jdbc.update(
            """
            INSERT INTO common.outbox (event_id, exchange, routing_key, event_type, payload)
            VALUES (gen_random_uuid(), 'missing', 'user.created', 'user.created', '{}')
            """,
        )

        repeat(2) { relay.run() }

        assertEquals(1, outboxSize())
    }

    private fun event(name: String) = UserEvent.Created(UUID.randomUUID(), name)

    private fun publish(event: UserEvent) = transaction.executeWithoutResult { publisher.publish(event) }

    private fun receive(expected: List<UserEvent>): List<Any> = rabbit.receiveAll(expected)

    /** The event can arrive just before the relay commits the delete. */
    private fun awaitEmptyOutbox() {
        val deadline = System.nanoTime() + 5_000_000_000
        while (outboxSize() != 0 && System.nanoTime() < deadline) Thread.sleep(50)
        assertEquals(0, outboxSize())
    }

    private fun outboxSize(): Int? = jdbc.queryForObject("SELECT count(*) FROM common.outbox", Int::class.java)

    private fun rabbitmqctl(command: String) {
        val result = rabbitContainer.execInContainer("rabbitmqctl", command)
        assertEquals(0, result.exitCode, result.stderr)
    }
}
