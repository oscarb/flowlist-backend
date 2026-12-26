package se.oscarb.flowlist.user.api.validation

import jakarta.validation.Constraint
import jakarta.validation.ConstraintValidator
import jakarta.validation.ConstraintValidatorContext
import jakarta.validation.Payload
import kotlin.reflect.KClass

/**
 * The rule for choosing a new password: length only, as NIST SP 800-63B says not to require
 * digits or symbols. Don't use it at login, or a later rule change locks out existing users.
 */
@Target(AnnotationTarget.FIELD, AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.RUNTIME)
@Constraint(validatedBy = [PasswordValidator::class])
annotation class Password(
    val message: String = "must be between $MIN_PASSWORD_LENGTH and $MAX_PASSWORD_LENGTH characters",
    // Bean Validation requires these two on every constraint
    val groups: Array<KClass<*>> = [],
    val payload: Array<KClass<out Payload>> = [],
)

const val MIN_PASSWORD_LENGTH = 15
const val MAX_PASSWORD_LENGTH = 128

class PasswordValidator : ConstraintValidator<Password, String> {

    override fun isValid(value: String?, context: ConstraintValidatorContext): Boolean {
        // By convention only @NotNull and @NotBlank reject null
        if (value == null) return true

        // Counts an emoji as one character; length and @Size count it as two
        return value.codePointCount(0, value.length) in MIN_PASSWORD_LENGTH..MAX_PASSWORD_LENGTH
    }
}
