package se.oscarb.flowlist.common.api

import org.springframework.security.core.annotation.AuthenticationPrincipal

/**
 * The user who sent the request, read from their access token. For a controller parameter of type
 * [se.oscarb.flowlist.common.domain.UserId].
 *
 * Doesn't work on public endpoints such as `/api/auth`, because tokens are never read there.
 */
@Target(AnnotationTarget.VALUE_PARAMETER)
// A parameter of the wrong type fails instead of silently becoming null
@AuthenticationPrincipal(errorOnInvalidType = true)
annotation class CurrentUserId
