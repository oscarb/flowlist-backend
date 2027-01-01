package se.oscarb.flowlist.common.domain.events

import java.time.Instant
import java.util.UUID

/** Published by the `user` module. */
sealed interface UserEvent : FlowlistEvent {

    override val exchange: String get() = EXCHANGE

    /**
     * A new account. Without the email, because no other module needs it (ADR-033).
     *
     * [eventId] and [occurredAt] must stay constructor parameters: otherwise reading the event from
     * JSON could replace them with new values.
     */
    data class Created(
        val userId: UUID,
        val displayName: String,
        override val eventId: UUID = UUID.randomUUID(),
        override val occurredAt: Instant = Instant.now(),
    ) : UserEvent {
        override val routingKey: String get() = CREATED_KEY
    }

    companion object {
        const val EXCHANGE = "user"
        const val CREATED_KEY = "user.created"
    }
}
