package se.oscarb.flowlist.common.infra.messaging

import org.springframework.amqp.core.ExchangeBuilder
import org.springframework.amqp.core.TopicExchange
import org.springframework.amqp.support.converter.MessageConverter
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import se.oscarb.flowlist.common.domain.events.UserEvent

/**
 * What publishers and consumers share. Each consuming module declares its own queues and bindings.
 *
 * Spring creates whatever is missing in RabbitMQ when the first connection opens, not at startup.
 */
@Configuration
class RabbitMqConfig {

    /** Spring Boot uses it for both RabbitTemplate and @RabbitListener. */
    @Bean
    fun messageConverter(): MessageConverter = eventMessageConverter()

    @Bean
    fun userExchange(): TopicExchange = ExchangeBuilder.topicExchange(UserEvent.EXCHANGE).durable(true).build()
}
