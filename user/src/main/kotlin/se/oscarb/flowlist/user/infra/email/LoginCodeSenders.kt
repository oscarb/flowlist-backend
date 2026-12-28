package se.oscarb.flowlist.user.infra.email

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component
import se.oscarb.flowlist.user.domain.LoginCodeSender

/** Local development only: shows the code in the log, so you can log in without an inbox. */
@Component
@Profile("local")
class LoggingLoginCodeSender : LoginCodeSender {

    override fun send(email: String, code: String) {
        log.info("Login code for {}: {}", email, code)
    }

    private companion object {
        val log: Logger = LoggerFactory.getLogger(LoggingLoginCodeSender::class.java)
    }
}

/** Placeholder until lesson 3.22 sends real email. Until then nobody can log in outside `local`. */
@Component
@Profile("!local")
class MissingLoginCodeSender : LoginCodeSender {

    override fun send(email: String, code: String) {
        log.warn("Login code not sent: sending email isn't built yet")
    }

    private companion object {
        val log: Logger = LoggerFactory.getLogger(MissingLoginCodeSender::class.java)
    }
}
