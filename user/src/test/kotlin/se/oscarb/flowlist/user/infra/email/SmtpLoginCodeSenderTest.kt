package se.oscarb.flowlist.user.infra.email

import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import jakarta.mail.MessagingException
import jakarta.mail.internet.AddressException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.mail.MailSendException
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.mail.javamail.JavaMailSenderImpl
import se.oscarb.flowlist.user.domain.LoginCodesUnavailableException
import java.net.ServerSocket
import java.time.Duration
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class SmtpLoginCodeSenderTest {

    private val mailSender = mockk<JavaMailSender>(relaxUnitFun = true)
    private val properties = LoginCodeEmailProperties("Flowlist <login@flowlist.example>")
    private val sender = SmtpLoginCodeSender(mailSender, properties)

    @Test
    fun `the email has the code and how long it works`() {
        val sent = slot<SimpleMailMessage>()

        sender.send(ANNA, "012345", TEN_MINUTES)

        verify { mailSender.send(capture(sent)) }
        assertEquals(listOf(ANNA), sent.captured.to?.toList())
        assertEquals("Flowlist <login@flowlist.example>", sent.captured.from)
        assertEquals("012345 is your Flowlist login code", sent.captured.subject)
        assertContains(sent.captured.text.orEmpty(), "012345")
        assertContains(sent.captured.text.orEmpty(), "10 minutes")
    }

    @Test
    fun `a rejected email says why, without the address`() {
        val rejection = MessagingException("550 5.1.1\r\n<$ANNA> rejected")
        every { mailSender.send(any<SimpleMailMessage>()) } throws
            MailSendException(mapOf<Any, Exception>(SimpleMailMessage() to rejection))

        val e = assertThrows<LoginCodesUnavailableException> { sender.send(ANNA, "012345", TEN_MINUTES) }

        val message = e.message.orEmpty()
        assertContains(message, "550 5.1.1 <email> rejected")
        assertFalse(ANNA in message)
        assertNull(e.cause, "The cause has the address, and a stack trace would show it")
    }

    @Test
    fun `a mail server that's down makes codes unavailable`() {
        // Nothing listens on this port once it's closed
        val closedPort = ServerSocket(0).use { it.localPort }
        val unreachable = JavaMailSenderImpl().apply {
            host = "127.0.0.1"
            port = closedPort
        }

        assertThrows<LoginCodesUnavailableException> {
            SmtpLoginCodeSender(unreachable, properties).send(ANNA, "012345", TEN_MINUTES)
        }
    }

    @Test
    fun `a missing from address fails the startup`() {
        // Spring leaves an unset variable as literal text
        assertThrows<AddressException> { LoginCodeEmailProperties("\${MAIL_FROM}") }
    }

    private companion object {
        const val ANNA = "anna@example.com"
        val TEN_MINUTES: Duration = Duration.ofMinutes(10)
    }
}
