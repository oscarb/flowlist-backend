package se.oscarb.flowlist.common.infra.messaging

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import org.springframework.amqp.support.converter.DefaultJacksonJavaTypeMapper
import org.springframework.amqp.support.converter.JacksonJavaTypeMapper.TypePrecedence
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter
import se.oscarb.flowlist.common.domain.events.FlowlistEvent
import se.oscarb.flowlist.common.domain.events.UserEvent
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.kotlinModule

/** Where a message carries the name of its event. Spring's default for JSON messages. */
internal const val EVENT_TYPE_HEADER = "__TypeId__"

/**
 * Every event that can be sent, by the name in the message's [EVENT_TYPE_HEADER].
 *
 * Messages carry these names instead of class names, so classes can be moved or renamed, and a
 * message can't choose which class is created. Never change a name: queued messages still use it.
 */
private val eventTypes: Map<String, Class<out FlowlistEvent>> = mapOf(
    UserEvent.CREATED_KEY to UserEvent.Created::class.java,
)

/** Converts events to and from JSON messages. */
internal fun eventMessageConverter(): JacksonJsonMessageConverter {
    // Its own mapper, so that changing the JSON of the HTTP API can't change queued messages
    val jsonMapper = JsonMapper.builder()
        .addModule(kotlinModule())
        .addMixIn(FlowlistEvent::class.java, FlowlistEventMixin::class.java)
        .build()

    val typeMapper = DefaultJacksonJavaTypeMapper().apply {
        setIdClassMapping(eventTypes)
        // By default, the listener's parameter type wins, even when the message is another event
        setTypePrecedence(TypePrecedence.TYPE_ID)
    }

    return JacksonJsonMessageConverter(jsonMapper).apply { setJavaTypeMapper(typeMapper) }
}

/** Jackson annotations for [FlowlistEvent], kept out of `domain`. Routing isn't part of the content. */
@JsonIgnoreProperties("exchange", "routingKey")
private interface FlowlistEventMixin
