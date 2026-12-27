package se.oscarb.flowlist.user.infra.database.entities

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UuidGenerator
import java.time.Instant
import java.util.UUID

/**
 * One login on one device, a row in `user_service.sessions`. It has no maximum age: it lasts
 * until it's revoked or its newest refresh token expires unused (ADR-023).
 */
@Entity
@Table(name = "sessions", schema = "user_service")
class SessionEntity(
    @Column(updatable = false)
    var userId: UUID,
) {
    /** Null until saved. */
    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    var id: UUID? = null
        protected set

    /** Null while the session is active. Once set, none of its refresh tokens may be accepted. */
    var revokedAt: Instant? = null

    // Set by Hibernate when the row is written; reading it before that throws
    @CreationTimestamp
    @Column(updatable = false)
    lateinit var createdAt: Instant
        protected set
}
