package se.oscarb.flowlist.user.domain

/** The form emails are stored in. Call it before saving an email or looking one up. */
fun normalizeEmail(email: String): String = email.lowercase()
