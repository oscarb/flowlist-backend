package se.oscarb.flowlist.notification.infra.messaging

import org.springframework.amqp.core.Binding
import org.springframework.amqp.core.BindingBuilder
import org.springframework.amqp.core.Queue
import org.springframework.amqp.core.QueueBuilder
import org.springframework.amqp.core.TopicExchange
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import se.oscarb.flowlist.common.domain.events.UserEvent

/** The queues this module reads, and which events end up in them. */
@Configuration
class NotificationQueues {

    // RabbitMQ can't change an existing queue's type or arguments: that takes deleting it, or a new name
    @Bean
    fun notificationUserEventsQueue(): Queue = QueueBuilder.durable(USER_EVENTS).classic().build()

    /** Only the events this module handles. Each new one needs its own binding. */
    @Bean
    fun notificationUserCreatedBinding(
        @Qualifier("notificationUserEventsQueue") queue: Queue,
        @Qualifier("userExchange") exchange: TopicExchange,
    ): Binding = BindingBuilder.bind(queue).to(exchange).with(UserEvent.CREATED_KEY)

    companion object {
        const val USER_EVENTS = "notification.user-events"
    }
}
