package com.graywatcher.sandbox.incidenthelper.service.llm

import jakarta.validation.Validator
import org.springframework.ai.chat.client.ChatClient
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor
import org.springframework.ai.converter.BeanOutputConverter
import org.springframework.ai.openai.OpenAiChatModel
import org.springframework.ai.openai.OpenAiChatOptions
import org.springframework.stereotype.Component

/**
 * Calls the chat model and returns a structured object of type [T], retrying with
 * validation feedback until the output passes validation or [maxAttempts] is reached.
 *
 * The model is constrained to the JSON schema derived from [T] (structural conformance).
 * Every candidate is then checked against [T]'s Jakarta Bean Validation constraints
 * (`@NotBlank`, `@NotEmpty`, cascaded `@Valid`, ...) and, on top of that, an optional
 * [validate] callback for semantic rules the annotations cannot express (e.g. an
 * enum-like field that must be one of a runtime-configured set). On failure the
 * rejection reasons are appended to the user message of the next attempt so the model
 * can correct itself.
 */
@Component
class StructuredChatClient(
    chatClientBuilder: ChatClient.Builder,
    private val validator: Validator,
) {
    private val chatClient = chatClientBuilder
        .defaultAdvisors(SimpleLoggerAdvisor())
        .build()

    fun <T : Any> call(
        type: Class<T>,
        system: String,
        user: String,
        maxAttempts: Int,
        validate: (T) -> ValidationResult = { ValidationResult.Valid },
    ): T {
        val schema = BeanOutputConverter(type).jsonSchema

        return retryWithValidation(
            outputType = type.simpleName,
            maxAttempts = maxAttempts,
            validate = { candidate -> validateConstraints(candidate, validate) },
        ) { feedback ->
            chatClient.prompt()
                .options(
                    OpenAiChatOptions.builder()
                        .responseFormat(
                            OpenAiChatModel.ResponseFormat().also {
                                it.jsonSchema = schema
                            }
                        )
                )
                .system(system)
                .user(withFeedback(user, feedback))
                .call()
                .entity(type)
        }
    }

    private fun <T : Any> validateConstraints(
        candidate: T,
        custom: (T) -> ValidationResult,
    ): ValidationResult {
        val constraintErrors = validator.validate(candidate)
            .map { "${it.propertyPath} ${it.message}" }
            .sorted()

        val customErrors = when (val result = custom(candidate)) {
            is ValidationResult.Valid -> emptyList()
            is ValidationResult.Invalid -> result.errors
        }

        return ValidationResult.build(constraintErrors + customErrors)
    }

    private fun withFeedback(user: String, feedback: List<String>): String =
        if (feedback.isEmpty()) {
            user
        } else {
            """
            $user

            Your previous response was rejected for these reasons:
            ${feedback.joinToString(separator = "\n") { "- $it" }}

            Return a corrected JSON object that fixes every issue listed above.
            """.trimIndent()
        }
}
