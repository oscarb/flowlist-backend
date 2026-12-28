package se.oscarb.flowlist.user.service

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/** Settings under `flowlist.login-code`. A bad value fails the startup. */
@ConfigurationProperties("flowlist.login-code")
class LoginCodeProperties(val lifetime: Duration) {
    init {
        require(lifetime.isPositive) { "flowlist.login-code.lifetime must be positive" }
    }
}
