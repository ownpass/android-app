package io.github.ownpass.android.api

import java.io.IOException

/** The id this app logs in with. */
const val CLIENT_ID = "android-app"

data class FieldError(val field: String, val message: String)

/** A problem+json answer of the server (docs/openapi.yaml, Problem). */
class ApiException(
    val status: Int,
    message: String,
    val code: String = "error",
    val errors: List<FieldError> = emptyList(),
) : IOException(message)
