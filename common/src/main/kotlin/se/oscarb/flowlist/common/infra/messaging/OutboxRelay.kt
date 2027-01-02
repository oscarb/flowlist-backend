package se.oscarb.flowlist.common.infra.messaging

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.amqp.core.Message
import org.springframework.amqp.core.MessageBuilder
import org.springframework.amqp.core.MessageProperties
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID

/**
 * Sends the events [EventPublisher] saved to RabbitMQ.
 *
 * An event can be sent twice: when the app stops after sending it but before the delete is
 * committed. Consumers recognize a duplicate by its event id.
 */
@Component
class OutboxRelay(
    private val jdbc: JdbcClient,
    private val rabbit: RabbitTemplate,
    private val transaction: TransactionTemplate,
) {
    @Volatile
    private var isFailing = false

    /** Runs again a second after the last run ended. What can't be sent stays in the table until then. */
    @Scheduled(fixedDelay = 1_000)
    fun run() {
        try {
            transaction.executeWithoutResult { sendBatch() }
            if (isFailing) log.info("Sending events works again")
            isFailing = false
        } catch (e: Exception) {
            // Once per outage, not every second
            if (!isFailing) log.error("Can't send events, retrying until it works", e)
            isFailing = true
        }
    }

    private fun sendBatch() {
        // The lock keeps other app instances from sending the same rows. They skip to the next ones
        val events = jdbc.sql("SELECT * FROM common.outbox ORDER BY position LIMIT :limit FOR UPDATE SKIP LOCKED")
            .param("limit", BATCH_SIZE)
            .query { row, _ ->
                OutboxEvent(
                    position = row.getLong("position"),
                    eventId = row.getObject("event_id", UUID::class.java),
                    exchange = row.getString("exchange"),
                    routingKey = row.getString("routing_key"),
                    eventType = row.getString("event_type"),
                    payload = row.getString("payload"),
                )
            }
            .list()
        if (events.isEmpty()) return

        // invoke: everything on one channel, because confirms are counted per channel
        rabbit.invoke { channel ->
            events.forEach { channel.send(it.exchange, it.routingKey, it.toMessage()) }
            // Without this, a message RabbitMQ never got would be deleted below
            channel.waitForConfirmsOrDie(CONFIRM_TIMEOUT_MILLIS)
        }

        jdbc.sql("DELETE FROM common.outbox WHERE position IN (:positions)")
            .param("positions", events.map { it.position })
            .update()
        // Not the payload: it contains personal data
        events.forEach { log.info("Sent event {} {}", it.routingKey, it.eventId) }
    }

    private class OutboxEvent(
        val position: Long,
        val eventId: UUID,
        val exchange: String,
        val routingKey: String,
        val eventType: String,
        val payload: String,
    ) {
        fun toMessage(): Message = MessageBuilder.withBody(payload.toByteArray())
            .setContentType(MessageProperties.CONTENT_TYPE_JSON)
            .setContentEncoding(Charsets.UTF_8.name())
            .setHeader(EVENT_TYPE_HEADER, eventType)
            .build()
    }

    private companion object {
        const val BATCH_SIZE = 100
        const val CONFIRM_TIMEOUT_MILLIS = 5_000L
        val log: Logger = LoggerFactory.getLogger(OutboxRelay::class.java)
    }
}
