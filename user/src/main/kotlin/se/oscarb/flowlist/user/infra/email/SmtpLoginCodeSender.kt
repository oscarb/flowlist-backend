package se.oscarb.flowlist.user.infra.email

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.mail.MailException
import org.springframework.mail.MailSendException
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.stereotype.Component
import se.oscarb.flowlist.user.domain.LoginCodeSender
import se.oscarb.flowlist.user.domain.LoginCodesUnavailableException
import java.time.Duration

/** Sends the code over SMTP: to Mailpit locally, to the email provider on stage and prod (ADR-031). */
@Component
@EnableConfigurationProperties(LoginCodeEmailProperties::class)
class SmtpLoginCodeSender(
    private val mailSender: JavaMailSender,
    private val properties: LoginCodeEmailProperties,
) : LoginCodeSender {

    override fun send(email: String, code: String, lifetime: Duration) {
        val message = SimpleMailMessage().apply {
            from = properties.from
            setTo(email)
            // Starts with the code: it shows in the notification, and mail apps don't group
            // different codes into one conversation, where it's easy to pick an old one
            subject = "$code is your Flowlist login code"
            text = """
                Your Flowlist login code is $code

                It works once, for ${lifetime.toMinutes()} minutes. A newer code replaces it.

                If you didn't ask for it, ignore this email. Never share the code with anyone.
            """.trimIndent()
        }

        try {
            mailSender.send(message)
        } catch (e: MailException) {
            // Without e as the cause: mail servers repeat the recipient in their errors, and a
            // logged stack trace would show it
            throw LoginCodesUnavailableException("sending failed: ${e.withoutAddresses()}")
        }
    }

    /** What the mail server or the connection said, on one line. */
    private fun MailException.withoutAddresses(): String {
        // Spring keeps a rejected message's error here instead of in the cause
        val rejection = (this as? MailSendException)?.messageExceptions?.firstOrNull()
        return (rejection ?: cause ?: this).toString()
            .replace(ADDRESS, "<email>")
            .replace(WHITESPACE, " ")
    }

    private companion object {
        val ADDRESS = Regex("""\S+@\S+""")
        val WHITESPACE = Regex("""\s+""")
    }
}
