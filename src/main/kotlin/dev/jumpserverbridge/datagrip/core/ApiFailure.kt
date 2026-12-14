package dev.jumpserverbridge.datagrip.core

import dev.jumpserverbridge.datagrip.BUNDLE
import dev.jumpserverbridge.datagrip.JumpServerBundle.message
import org.jetbrains.annotations.PropertyKey

enum class FailureKind(@PropertyKey(resourceBundle = BUNDLE) private val key: String) {
    INVALID_CONFIGURATION("error.configuration"),
    INVALID_RESPONSE("error.response"),
    UNAUTHENTICATED("error.authentication"),
    FORBIDDEN("error.forbidden"),
    APPROVAL_REQUIRED("error.approval"),
    TIMEOUT("error.timeout"),
    NETWORK("error.network");

    val description: String get() = message(key)
}

class ApiFailure(val kind: FailureKind, val status: Int? = null) :
    RuntimeException(kind.description + (status?.let { " (HTTP $it)" } ?: ""))
