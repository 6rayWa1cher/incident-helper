package com.graywatcher.sandbox.incidenthelper.jpa

import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.annotation.JsonPropertyDescription
import jakarta.persistence.*
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Size
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import java.time.Instant

@Entity
@Table(name = "agent_query")
class AgentQueryEntity(
    @Id
    @GeneratedValue
    var id: Long? = null,

    @Column(nullable = false)
    var userPrompt: String,

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    var agentResponse: AgentResponse? = null,

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    var status: Status = Status.NEW,

    @CreatedDate
    @Column(nullable = false)
    var createdAt: Instant = Instant.now(),

    @LastModifiedDate
    @Column(nullable = false)
    var updatedAt: Instant = Instant.now(),
) {
    enum class Status {
        NEW, PARSING, SEARCHING, ANALYZING, COMPLETE, ERROR
    }

    data class AgentResponse(
        @field:NotBlank
        @JsonProperty(required = true)
        @JsonPropertyDescription(
            "Short label for the kind of incident, e.g. 'payment provider outage' or 'authentication failure'"
        )
        val category: String,
        @field:NotBlank
        @JsonProperty(required = true)
        @JsonPropertyDescription(
            "One or two sentences describing what is happening"
        )
        val summary: String,
        @JsonProperty(required = true)
        @JsonPropertyDescription(
            "Overall severity judged by user and business impact"
        )
        val severity: Severity,
        @field:NotEmpty
        @field:Size(max = 3)
        @field:Valid
        @JsonProperty(required = true)
        @JsonPropertyDescription(
            "Likely root causes, ordered most likely first; at most 3"
        )
        val hypotheses: List<Hypothesis>,
    ) {
        enum class Severity {
            LOW, MEDIUM, HIGH
        }

        data class Hypothesis(
            @field:NotBlank
            @JsonProperty(required = true)
            @JsonPropertyDescription(
                "Short name of the suspected root cause"
            )
            val title: String,
            @field:NotBlank
            @JsonProperty(required = true)
            @JsonPropertyDescription(
                "Why this cause is suspected, referencing the observations, errors and similar past incidents"
            )
            val reasoning: String,
            @field:Size(min = 2, max = 3)
            @JsonProperty(required = true)
            @JsonPropertyDescription(
                "Concrete actions to confirm or rule out this hypothesis; 2 to 3 steps"
            )
            val nextSteps: List<String>,
        )
    }
}