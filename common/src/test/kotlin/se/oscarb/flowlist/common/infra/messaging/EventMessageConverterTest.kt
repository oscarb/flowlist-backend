package se.oscarb.flowlist.common.infra.messaging

import org.junit.jupiter.api.assertThrows
import org.springframework.amqp.core.Message
import org.springframework.amqp.core.MessageProperties
import org.springframework.amqp.support.converter.DefaultJacksonJavaTypeMapper
import se.oscarb.flowlist.common.domain.events.UserEvent
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import java.util.UUID
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EventMessageConverterTest {

    private val converter = eventMessageConverter()

    private val event = UserEvent.Created(
        userId = UUID.fromString("00000000-0000-0000-0000-000000000001"),
        displayName = "Åsa",
        eventId = UUID.fromString("00000000-0000-0000-0000-000000000002"),
        occurredAt = Instant.parse("2027-01-02T10:15:30.123456Z"),
    )

    @Test
    fun `an event is the same after a round trip`() {
        // Includes eventId and occurredAt, which have default values that could hide a lost one
        assertEquals(event, converter.fromMessage(toMessage(event)))
    }

    // Queues can hold messages from an older version, so a failure here may mean a breaking change
    @Test
    fun `the JSON has the content but not the routing`() {
        val expected = """
            {
              "userId": "00000000-0000-0000-0000-000000000001",
              "displayName": "Åsa",
              "eventId": "00000000-0000-0000-0000-000000000002",
              "occurredAt": "2027-01-02T10:15:30.123456Z"
            }
        """
        val json = JsonMapper()

        assertEquals(json.readTree(expected), json.readTree(toMessage(event).body))
    }

    @Test
    fun `a field added by a newer version is ignored`() {
        val body = toMessage(event).body.decodeToString().replaceFirst("{", """{"addedLater":true,""")

        assertEquals(event, converter.fromMessage(message(body, typeId = "user.created")))
    }

    @Test
    fun `the message names the event, not its class`() {
        assertEquals("user.created", toMessage(event).messageProperties.headers[TYPE_ID])
    }

    @Test
    fun `a class name in the message is rejected`() {
        val body = toMessage(event).body.decodeToString()

        assertThrows<IllegalArgumentException> {
            converter.fromMessage(message(body, typeId = UserEvent.Created::class.java.name))
        }
    }

    @Test
    fun `the name in the message wins over the listener's parameter type`() {
        val message = toMessage(event)
        // What Spring sets for a listener that takes a String
        message.messageProperties.inferredArgumentType = String::class.java

        assertEquals(event, converter.fromMessage(message))
    }

    @Test
    fun `every user event is registered`() {
        val events = concreteSubclasses(UserEvent::class)
        val registered = (converter.javaTypeMapper as DefaultJacksonJavaTypeMapper)
            .idClassMapping.values

        assertTrue(events.isNotEmpty())
        assertEquals(emptyList(), events.map { it.java }.filterNot { it in registered })
    }

    private fun concreteSubclasses(type: KClass<*>): List<KClass<*>> =
        if (type.isSealed) type.sealedSubclasses.flatMap(::concreteSubclasses) else listOf(type)

    private fun toMessage(event: UserEvent): Message = converter.toMessage(event, MessageProperties())

    private fun message(body: String, typeId: String) = Message(
        body.toByteArray(),
        MessageProperties().apply {
            contentType = MessageProperties.CONTENT_TYPE_JSON
            setHeader(TYPE_ID, typeId)
        },
    )

    private companion object {
        const val TYPE_ID = "__TypeId__"
    }
}
