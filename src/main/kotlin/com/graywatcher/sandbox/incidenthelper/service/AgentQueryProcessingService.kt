package com.graywatcher.sandbox.incidenthelper.service

import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.annotation.JsonPropertyDescription
import com.graywatcher.sandbox.incidenthelper.config.AgentConfig
import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity
import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity.Status
import com.graywatcher.sandbox.incidenthelper.jpa.repo.AgentQueryRepository
import com.graywatcher.sandbox.incidenthelper.service.event.AgentQueryCreated
import com.graywatcher.sandbox.incidenthelper.service.llm.StructuredChatClient
import com.graywatcher.sandbox.incidenthelper.service.llm.ValidationResult
import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.event.TransactionalEventListener
import org.springframework.transaction.support.TransactionTemplate

@Service
class AgentQueryProcessingService(
    private val agentQueryRepository: AgentQueryRepository,
    private val incidentVectorStoreService: IncidentVectorStoreService,
    private val agentProperties: AgentConfig.AgentProperties,
    private val transactionTemplate: TransactionTemplate,
    private val structuredChatClient: StructuredChatClient,
) {
    @Async
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @TransactionalEventListener
    fun handleAgentQueryCreated(event: AgentQueryCreated) {
        val id = event.id
        logger.info { "Processing agent query $id" }

        try {
            val userPrompt = getUserPrompt(id)

            updateAgentQueryStatus(id, Status.PARSING)
            logger.info { "Parsing user prompt for query $id" }
            val parsedUserPrompt: ParsedUserPrompt = parseUserPrompt(userPrompt = userPrompt)
            logger.info { "Parsed query $id: affectedServices=${parsedUserPrompt.affectedServices}" }

            updateAgentQueryStatus(id, Status.SEARCHING)
            logger.info { "Searching for incidents relevant to query $id" }
            val relevantIncidents: List<String> = getRelevantIncidents(parsedUserPrompt = parsedUserPrompt)
            logger.info { "Found ${relevantIncidents.size} relevant incidents for query $id" }

            updateAgentQueryStatus(id, Status.ANALYZING)
            logger.info { "Generating triage analysis for query $id" }
            val agentResponse = generateResult(
                userPrompt = userPrompt,
                parsedUserPrompt = parsedUserPrompt,
                relevantIncidents = relevantIncidents,
            )

            updateAgentQueryWithComplete(id, agentResponse)
            logger.info { "Completed agent query $id" }
        } catch (e: Exception) {
            logger.error(e) { "Error while handling query $id" }
            updateAgentQueryStatus(id, Status.ERROR)
        }
    }

    private fun getUserPrompt(id: Long): String =
        agentQueryRepository.findById(id).orElseThrow().userPrompt

    private fun updateAgentQueryStatus(id: Long, status: Status) {
        transactionTemplate.executeWithoutResult {
            val query = agentQueryRepository.findById(id).orElseThrow()

            query.status = status

            agentQueryRepository.save(query)
        }
    }

    private fun updateAgentQueryWithComplete(
        id: Long,
        agentResponse: AgentQueryEntity.AgentResponse,
    ) {
        transactionTemplate.executeWithoutResult {
            val query = agentQueryRepository.findById(id).orElseThrow()

            query.status = Status.COMPLETE
            query.agentResponse = agentResponse

            agentQueryRepository.save(query)
        }
    }

    private fun parseUserPrompt(userPrompt: String): ParsedUserPrompt {
        val services =
            agentProperties.services.joinToString(separator = "\n") {
                "- ${it.name}: ${it.description}"
            }

        return structuredChatClient.call(
            type = ParsedUserPrompt::class.java,
            maxAttempts = agentProperties.maxLlmAttempts,
            validate = ::validateParsedUserPrompt,
            system = """
                You are the extraction stage of an incident-triage pipeline.
                Extract ONLY facts explicitly stated in the report. Do not diagnose,
                guess root causes, or add anything not in the text.

                Known services (map mentions to these exact names):
                $services
            """.trimIndent(),
            user = """
                Extract from the following incident report:
                $userPrompt
            """.trimIndent(),
        )
    }

    // Bean Validation (annotations on ParsedUserPrompt) covers presence and the non-blank
    // retrievalQuery; this custom validator adds what annotations cannot express here:
    // every affected service must be a runtime-configured service, and the string lists
    // must not contain blank entries (container-element constraints do not fire in Kotlin).
    private fun validateParsedUserPrompt(parsed: ParsedUserPrompt): ValidationResult {
        val knownServices = agentProperties.services.map { it.name }.toSet()
        val errors = mutableListOf<String>()

        val unknownServices = parsed.affectedServices
            .map { it.trim() }
            .filter { it.isNotEmpty() && it !in knownServices }
            .distinct()
        if (unknownServices.isNotEmpty()) {
            errors += "unknown services $unknownServices; affectedServices must only contain values from $knownServices"
        }
        if (parsed.affectedServices.any { it.isBlank() }) {
            errors += "affectedServices must not contain blank entries"
        }
        if (parsed.observations.any { it.isBlank() }) {
            errors += "observations must not contain blank entries"
        }
        if (parsed.errors.any { it.isBlank() }) {
            errors += "errors must not contain blank entries"
        }

        return ValidationResult.build(errors)
    }

    private fun getRelevantIncidents(parsedUserPrompt: ParsedUserPrompt): List<String> =
        incidentVectorStoreService.retrieveRelevantIncidents(
            retrievalQuery = parsedUserPrompt.retrievalQuery,
            count = agentProperties.prepopulateIncidentsCount,
        ).map {
            "[${it.ticket}] ${it.summary}:\n${it.description}"
        }

    private fun generateResult(
        userPrompt: String,
        parsedUserPrompt: ParsedUserPrompt,
        relevantIncidents: List<String>,
    ): AgentQueryEntity.AgentResponse {
        val affectedServices = parsedUserPrompt.affectedServices.joinToBulletList()
        val observations = parsedUserPrompt.observations
            .ifEmpty { listOf("(none provided)") }
            .joinToBulletList()
        val errors = parsedUserPrompt.errors
            .ifEmpty { listOf("(none provided)") }
            .joinToBulletList()
        val pastIncidents = relevantIncidents
            .ifEmpty { listOf("(no similar past incidents found)") }
            .joinToBulletList()

        return structuredChatClient.call(
            type = AgentQueryEntity.AgentResponse::class.java,
            maxAttempts = agentProperties.maxLlmAttempts,
            validate = ::validateAgentResponse,
            system = """
                You are an incident triage assistant for a payment platform. Using the
                reported incident and any similar past incidents, produce a concise triage analysis.

                System overview:
                ${agentProperties.systemDescription}

                Base the analysis only on the information provided. Do not invent services or facts.
                Order hypotheses from most to least likely, and ground each one in the reported
                observations, errors and the similar past incidents where they are relevant.
            """.trimIndent(),
            user = """
                Reported incident:
                $userPrompt

                Extracted affected services:
                $affectedServices

                Extracted observations:
                $observations

                Extracted errors:
                $errors

                Similar past incidents:
                $pastIncidents
            """.trimIndent(),
        )
    }

    private fun List<String>.joinToBulletList() = this.joinToString(separator = "\n") { "- $it" }

    // Bean Validation on AgentResponse covers presence, non-blank scalar fields and the
    // cascade into each hypothesis; this only adds the per-element rule annotations cannot
    // express here: next steps must not contain blank entries.
    private fun validateAgentResponse(response: AgentQueryEntity.AgentResponse): ValidationResult {
        val errors = mutableListOf<String>()

        response.hypotheses.forEachIndexed { index, hypothesis ->
            if (hypothesis.nextSteps.any { it.isBlank() }) {
                errors += "hypotheses[$index].nextSteps must not contain blank entries"
            }
        }

        return ValidationResult.build(errors)
    }

    private data class ParsedUserPrompt(
        @field:NotEmpty
        @JsonProperty(required = true)
        @JsonPropertyDescription(
            "One or more affected service names, copied exactly from the Known services list"
        )
        val affectedServices: List<String>,
        @JsonProperty(required = true)
        @JsonPropertyDescription(
            "Symptoms and behaviours the reporter observed, paraphrased from the report " +
                "(e.g. 'checkout page hangs', 'users report being logged out'). " +
                "Do NOT put error messages or codes here - those belong in 'errors'."
        )
        val observations: List<String>,
        @JsonProperty(required = true)
        @JsonPropertyDescription(
            "Error messages, codes, exceptions or HTTP statuses explicitly quoted in the report " +
                "(e.g. 'HTTP 503', 'connection timeout', 'NullPointerException'). " +
                "Do NOT put general symptoms here - those belong in 'observations'."
        )
        val errors: List<String>,
        @field:NotBlank
        @JsonProperty(required = true)
        @JsonPropertyDescription(
            "Query to find relevant incidents"
        )
        val retrievalQuery: String
    )

    companion object {
        private val logger = KotlinLogging.logger {}
    }
}