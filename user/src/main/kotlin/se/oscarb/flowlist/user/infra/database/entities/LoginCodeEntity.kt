package se.oscarb.flowlist.user.infra.database.entities

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

/**
 * A row in `user_service.login_codes`, the newest code for an email. Read-only here: simultaneous
 * requests touch the same row, so `LoginCodeRepository` does every write in a single statement.
 */
@Entity
@Table(name = "login_codes", schema = "user_service")
class LoginCodeEntity(
    /** Always lowercase; the database rejects anything else. */
    @Id
    val email: String,
    /** An HMAC, always 32 bytes; the database rejects anything else. */
    val hashedCode: ByteArray,
    val attemptsLeft: Int,
    val expiresAt: Instant,
)
