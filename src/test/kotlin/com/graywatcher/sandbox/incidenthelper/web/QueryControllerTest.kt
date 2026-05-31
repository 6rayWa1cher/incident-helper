package com.graywatcher.sandbox.incidenthelper.web

import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity
import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity.AgentResponse
import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity.AgentResponse.Hypothesis
import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity.AgentResponse.Severity
import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity.Status
import com.graywatcher.sandbox.incidenthelper.service.AgentService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import java.time.Instant

@WebMvcTest(QueryController::class)
class QueryControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @MockitoBean
    private lateinit var agentService: AgentService

    @Test
    fun `the polled list fragment renders a completed response live`() {
        // given
        given(agentService.findAllNewestFirst()).willReturn(listOf(completedQuery()))

        // when
        val body = mockMvc.perform(get("/queries/list"))
            .andReturn().response.contentAsString

        // then
        assertThat(body)
            .contains("payment provider outage")
            .contains("Payments are failing with provider timeouts.")
            .contains("Provider degradation")
            .doesNotContain("No response yet.")
    }

    @Test
    fun `a running query renders the step circle filled to the current stage`() {
        // given
        given(agentService.findAllNewestFirst()).willReturn(listOf(runningQuery(Status.SEARCHING)))

        // when
        val body = mockMvc.perform(get("/queries/list"))
            .andReturn().response.contentAsString

        // then
        // SEARCHING is the second of three stages, so the circle is painted halfway.
        assertThat(body)
            .contains("class=\"progress\"")
            .contains("--progress: 50%")
            .contains("role=\"progressbar\"")
            .doesNotContain("class=\"spinner\"")
    }

    @Test
    fun `the response panel is not frozen with hx-preserve across polls`() {
        // given
        given(agentService.findAllNewestFirst()).willReturn(listOf(completedQuery()))

        // when
        val body = mockMvc.perform(get("/queries/list"))
            .andReturn().response.contentAsString

        // then
        // hx-preserve keeps the existing DOM node intact across swaps, so the response would
        // stay "No response yet." forever; the polled fragment must never carry it.
        assertThat(body).doesNotContain("hx-preserve")
    }

    private fun runningQuery(status: Status): AgentQueryEntity =
        AgentQueryEntity(
            id = 2L,
            userPrompt = "Checkout is timing out.",
            status = status,
            createdAt = Instant.parse("2026-05-31T12:05:00Z"),
            updatedAt = Instant.parse("2026-05-31T12:05:00Z"),
        )

    private fun completedQuery(): AgentQueryEntity =
        AgentQueryEntity(
            id = 1L,
            userPrompt = "Cards are being declined.",
            status = Status.COMPLETE,
            agentResponse = AgentResponse(
                category = "payment provider outage",
                summary = "Payments are failing with provider timeouts.",
                severity = Severity.HIGH,
                hypotheses = listOf(
                    Hypothesis(
                        title = "Provider degradation",
                        reasoning = "Multiple 5xx responses from the provider.",
                        nextSteps = listOf("Check the provider status page"),
                    ),
                ),
            ),
            createdAt = Instant.parse("2026-05-31T12:00:00Z"),
            updatedAt = Instant.parse("2026-05-31T12:00:00Z"),
        )
}
