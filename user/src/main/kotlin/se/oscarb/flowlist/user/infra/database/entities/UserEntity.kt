package se.oscarb.flowlist.user.infra.database.entities

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import org.hibernate.annotations.UuidGenerator
import java.time.Instant
import java.util.UUID

/**
 * A row in `user_service.users`. Constraints and indexes are in the Flyway migration.
 *
 * Not a data class: its `toString()` would print the password hash, and its `equals()`
 * would change when Hibernate assigns the id.
 */
@Entity
@Table(name = "users", schema = "user_service")
class UserEntity(
    /** Always lowercase; the database rejects anything else. */
    var email: String,
    var displayName: String,
    var hashedPassword: String,
    var hasEmailVerified: Boolean = false,
) {
    /**
     * Null until saved. Only Hibernate sets it: with an id assigned in code,
     * Spring Data's `save()` would treat a new user as an existing row.
     */
    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    var id: UUID? = null
        protected set

    // Set by Hibernate when the row is written; reading them before that throws
    @CreationTimestamp
    @Column(updatable = false)
    lateinit var createdAt: Instant
        protected set

    @UpdateTimestamp
    lateinit var updatedAt: Instant
        protected set
}
