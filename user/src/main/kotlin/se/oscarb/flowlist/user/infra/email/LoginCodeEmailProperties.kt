package se.oscarb.flowlist.user.infra.email

import jakarta.mail.internet.InternetAddress
import org.springframework.boot.context.properties.ConfigurationProperties

/** Settings under `flowlist.login-code.email`. A bad address fails the startup, not the first login. */
@ConfigurationProperties("flowlist.login-code.email")
class LoginCodeEmailProperties(val from: String) {
    init {
        InternetAddress(from).validate()
    }
}
