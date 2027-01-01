package se.oscarb.flowlist.common.domain.events

import java.time.Instant
import java.util.UUID

/**
 * Something that happened in one module and that others may react to, sent through RabbitMQ.
 *
 * Events are stored as JSON in queues, where new code can read what old code wrote. Adding an
 * optional property is safe; renaming or removing one isn't.
 */
interface FlowlistEvent {
    /** The same each time a message is delivered, so a consumer can recognize a duplicate. */
    val eventId: UUID
    val occurredAt: Instant

    /** The RabbitMQ exchange it's sent to, one per publishing module. */
    val exchange: String

    /** What queues select events by, such as `user.created`. */
    val routingKey: String
}
