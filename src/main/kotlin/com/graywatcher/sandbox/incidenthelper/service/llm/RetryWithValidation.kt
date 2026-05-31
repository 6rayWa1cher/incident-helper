package com.graywatcher.sandbox.incidenthelper.service.llm

import io.github.oshai.kotlinlogging.KotlinLogging

private val logger = KotlinLogging.logger {}

/**
 * Calls [call] up to [maxAttempts] times, validating each result with [validate].
 *
 * On rejection the validation errors are fed back into the next [call] invocation,
 * so the caller can re-prompt the model with the specific reasons it failed. A null
 * result is treated as a validation failure. Once the attempts are exhausted an
 * [AgentOutputValidationException] is thrown carrying the last set of errors.
 */
internal fun <T : Any> retryWithValidation(
    outputType: String,
    maxAttempts: Int,
    validate: (T) -> ValidationResult,
    call: (feedback: List<String>) -> T?,
): T {
    var feedback = emptyList<String>()

    repeat(maxAttempts) { attempt ->
        val candidate = call(feedback)

        if (candidate != null) {
            when (val result = validate(candidate)) {
                is ValidationResult.Valid -> return candidate
                is ValidationResult.Invalid -> {
                    feedback = result.errors
                    logger.warn { "Attempt ${attempt + 1}/$maxAttempts for $outputType rejected: ${result.errors}" }
                }
            }
        } else {
            feedback = listOf("Model returned no parseable output")
            logger.warn { "Attempt ${attempt + 1}/$maxAttempts for $outputType returned no parseable output" }
        }
    }

    throw AgentOutputValidationException(
        outputType = outputType,
        attempts = maxAttempts,
        errors = feedback,
    )
}
