package se.oscarb.flowlist

import org.springframework.amqp.rabbit.core.RabbitTemplate
import se.oscarb.flowlist.common.domain.events.UserEvent

/**
 * Reads the notification queue until every event in [expected] has arrived, and then whatever else
 * is there, so duplicates and [unexpected] events are included. Skips events of other tests, which
 * share the queue.
 */
fun RabbitTemplate.receiveAll(expected: List<UserEvent>, unexpected: List<UserEvent> = emptyList()): List<Any> {
    val awaited = expected.map { it.eventId }.toSet()
    val relevant = awaited + unexpected.map { it.eventId }
    val received = mutableListOf<UserEvent>()
    while (true) {
        val isComplete = received.map { it.eventId }.containsAll(awaited)
        val event = receiveAndConvert("notification.user-events", if (isComplete) 500 else 15_000) ?: return received
        if (event is UserEvent && event.eventId in relevant) received += event
    }
}
