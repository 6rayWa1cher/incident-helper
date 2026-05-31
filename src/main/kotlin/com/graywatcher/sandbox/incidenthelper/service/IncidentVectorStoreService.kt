package com.graywatcher.sandbox.incidenthelper.service

import com.graywatcher.sandbox.incidenthelper.jpa.IncidentEntity
import com.graywatcher.sandbox.incidenthelper.jpa.repo.IncidentRepository
import com.graywatcher.sandbox.incidenthelper.service.event.IncidentCreated
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.ai.document.Document
import org.springframework.ai.vectorstore.SearchRequest
import org.springframework.ai.vectorstore.VectorStore
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.event.TransactionalEventListener
import java.time.Instant
import java.util.*

@Service
class IncidentVectorStoreService(
    private val incidentRepository: IncidentRepository,
    private val vectorStore: VectorStore,
) {
    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener
    fun handleIncidentCreated(incidentCreated: IncidentCreated) {
        val id = incidentCreated.id

        val incident = incidentRepository.findById(id).orElseThrow()

        try {
            val title = if (!incident.ticket.isNullOrBlank()) {
                "# [${incident.ticket}] ${incident.summary}\n"
            } else {
                "# ${incident.summary}\n"
            }

            val document = Document.builder()
                .id(id.toString())
                .text(
                    title + incident.description
                )
                .build()

            vectorStore.add(listOf(document))
        } catch (e: Exception) {
            logger.error(e) { "Error while adding incident $id to vector store" }
            return
        }

        try {
            incident.embeddedAt = Instant.now()
            incidentRepository.save(incident)
        } catch (e: Exception) {
            logger.error(e) { "Error while updating incident $id in the db" }
        }
    }

    fun retrieveRelevantIncidents(
        retrievalQuery: String,
        count: Int,
    ): List<IncidentEntity> {
        val documents = vectorStore.similaritySearch(
            SearchRequest.builder()
                .query(retrievalQuery)
                .topK(count)
                .similarityThreshold(SIMILARITY_THRESHOLD)
                .build()
        )

        val incidents = incidentRepository.findAllById(
            documents.map { UUID.fromString(it.id) }
        ).associateBy { it.id!! }

        return documents.map { incidents[UUID.fromString(it.id)]!! }
    }

    companion object {
        private val logger = KotlinLogging.logger {}

        private const val SIMILARITY_THRESHOLD = 0.6
    }
}