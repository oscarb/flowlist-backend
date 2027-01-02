package se.oscarb.flowlist.common.infra.messaging

import org.springframework.amqp.core.MessageProperties
import org.springframework.amqp.support.converter.MessageConverter
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import se.oscarb.flowlist.common.domain.events.FlowlistEvent

/**
 * Publishes events by saving them in the outbox table. [OutboxRelay] sends them to RabbitMQ after
 * the commit, so an event is sent if, and only if, the change it describes was saved (ADR-035).
 */
@Component
class EventPublisher(
    private val jdbc: JdbcClient,
    private val messageConverter: MessageConverter,
) {

    /** MANDATORY: throws if the caller has no transaction, because the guarantee depends on it. */
    @Transactional(propagation = Propagation.MANDATORY)
    fun publish(event: FlowlistEvent) {
        // Converted here, so an event that can't be converted fails its own request, not the relay
        val message = messageConverter.toMessage(event, MessageProperties())

        jdbc.sql(
            """
            INSERT INTO common.outbox (event_id, exchange, routing_key, event_type, payload)
            VALUES (:eventId, :exchange, :routingKey, :eventType, :payload)
            """,
        )
            .param("eventId", event.eventId)
            .param("exchange", event.exchange)
            .param("routingKey", event.routingKey)
            .param("eventType", message.messageProperties.getHeader<String>(EVENT_TYPE_HEADER))
            .param("payload", message.body.decodeToString())
            .update()
    }
}
