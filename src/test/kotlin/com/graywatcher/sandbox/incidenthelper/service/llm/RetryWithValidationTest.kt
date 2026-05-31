package com.graywatcher.sandbox.incidenthelper.service.llm

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class RetryWithValidationTest {

    @Test
    fun `returns the first valid result without retrying`() {
        // given
        var calls = 0

        // when
        val result = retryWithValidation(
            outputType = "String",
            maxAttempts = 3,
            validate = { ValidationResult.Valid },
        ) { _ ->
            calls++
            "ok"
        }

        // then
        assertThat(result).isEqualTo("ok")
        assertThat(calls).isEqualTo(1)
    }

    @Test
    fun `retries feeding the validation errors back until the result is valid`() {
        // given
        val feedbackSeen = mutableListOf<List<String>>()
        var attempt = 0
        val validate: (String) -> ValidationResult = { value ->
            if (value == "good") ValidationResult.Valid
            else ValidationResult.Invalid(listOf("bad value: $value"))
        }

        // when
        val result = retryWithValidation(
            outputType = "String",
            maxAttempts = 5,
            validate = validate,
        ) { feedback ->
            feedbackSeen += feedback
            if (attempt++ < 2) "wrong" else "good"
        }

        // then
        assertThat(result).isEqualTo("good")
        assertThat(feedbackSeen).hasSize(3)
        assertThat(feedbackSeen[0]).isEmpty()
        assertThat(feedbackSeen[1]).containsExactly("bad value: wrong")
        assertThat(feedbackSeen[2]).containsExactly("bad value: wrong")
    }

    @Test
    fun `throws after exhausting attempts carrying the last validation errors`() {
        // given
        val validate: (String) -> ValidationResult = {
            ValidationResult.Invalid(listOf("always bad"))
        }

        // when then
        assertThatThrownBy {
            retryWithValidation(
                outputType = "ParsedUserPrompt",
                maxAttempts = 2,
                validate = validate,
            ) { "nope" }
        }.isInstanceOfSatisfying(AgentOutputValidationException::class.java) { ex ->
            assertThat(ex.outputType).isEqualTo("ParsedUserPrompt")
            assertThat(ex.attempts).isEqualTo(2)
            assertThat(ex.errors).containsExactly("always bad")
        }
    }

    @Test
    fun `treats a null result as a validation failure`() {
        // given when then
        assertThatThrownBy {
            retryWithValidation<String>(
                outputType = "String",
                maxAttempts = 1,
                validate = { ValidationResult.Valid },
            ) { null }
        }.isInstanceOfSatisfying(AgentOutputValidationException::class.java) { ex ->
            assertThat(ex.errors).containsExactly("Model returned no parseable output")
        }
    }
}
