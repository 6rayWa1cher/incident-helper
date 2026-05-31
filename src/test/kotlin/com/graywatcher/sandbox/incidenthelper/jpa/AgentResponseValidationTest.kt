package com.graywatcher.sandbox.incidenthelper.jpa

import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity.AgentResponse
import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity.AgentResponse.Hypothesis
import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity.AgentResponse.Severity
import jakarta.validation.Validation
import jakarta.validation.Validator
import jakarta.validation.ValidatorFactory
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class AgentResponseValidationTest {

    @Test
    fun `a fully populated response has no violations`() {
        // given
        val response = AgentResponse(
            category = "payment provider outage",
            summary = "Payments are failing with provider timeouts.",
            severity = Severity.HIGH,
            hypotheses = listOf(
                Hypothesis(
                    title = "Provider degradation",
                    reasoning = "Multiple 5xx responses from the provider.",
                    nextSteps = listOf("Check the provider status page"),
                )
            ),
        )

        // when
        val violations = validator.validate(response)

        // then
        assertThat(violations).isEmpty()
    }

    @Test
    fun `blank fields and empty hypotheses are reported`() {
        // given
        val response = AgentResponse(
            category = "  ",
            summary = "",
            severity = Severity.LOW,
            hypotheses = emptyList(),
        )

        // when
        val paths = validator.validate(response).map { it.propertyPath.toString() }

        // then
        assertThat(paths).contains("category", "summary", "hypotheses")
    }

    @Test
    fun `constraints cascade into each hypothesis`() {
        // given
        val response = AgentResponse(
            category = "auth failure",
            summary = "Logins are rejected.",
            severity = Severity.MEDIUM,
            hypotheses = listOf(
                Hypothesis(title = "", reasoning = "token issue", nextSteps = emptyList()),
            ),
        )

        // when
        val paths = validator.validate(response).map { it.propertyPath.toString() }

        // then
        assertThat(paths).anyMatch { it.startsWith("hypotheses[0].title") }
        assertThat(paths).anyMatch { it.startsWith("hypotheses[0].nextSteps") }
    }

    companion object {
        private lateinit var factory: ValidatorFactory
        private lateinit var validator: Validator

        @BeforeAll
        @JvmStatic
        fun setUp() {
            factory = Validation.buildDefaultValidatorFactory()
            validator = factory.validator
        }

        @AfterAll
        @JvmStatic
        fun tearDown() {
            factory.close()
        }
    }
}
