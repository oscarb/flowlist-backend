package se.oscarb.flowlist.user.service

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/** Settings under `flowlist.session`. A bad value fails the startup. */
@ConfigurationProperties("flowlist.session")
class SessionProperties(val refreshTokenLifetime: Duration) {
    init {
        require(refreshTokenLifetime.isPositive) { "flowlist.session.refresh-token-lifetime must be positive" }
    }
}
