package se.oscarb.flowlist.common.domain

import java.util.UUID

/**
 * Identifies a user across modules. Used in `domain` and `service` code;
 * entities and DTOs hold the plain [UUID] and convert in their mappers.
 */
inline value class UserId(val value: UUID)
