package se.oscarb.flowlist.user.infra.database.entities

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UuidGenerator
import java.time.Instant
import java.util.UUID

/** A row in `user_service.refresh_tokens`. Holds the token's hash, never the token itself. */
@Entity
@Table(name = "refresh_tokens", schema = "user_service")
class RefreshTokenEntity(
    // JPA loads a @ManyToOne eagerly unless told otherwise
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", updatable = false)
    var session: SessionEntity,

    /** SHA-256, always 32 bytes; the database rejects anything else. */
    @Column(updatable = false)
    var hashedToken: ByteArray,

    @Column(updatable = false)
    var expiresAt: Instant,
) {
    /** Null until saved. */
    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    var id: UUID? = null
        protected set

    /** Null until the token is exchanged for a new one. Seeing it again after that means it leaked. */
    var usedAt: Instant? = null

    // Set by Hibernate when the row is written; reading it before that throws
    @CreationTimestamp
    @Column(updatable = false)
    lateinit var createdAt: Instant
        protected set
}
