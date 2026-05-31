package com.graywatcher.sandbox.incidenthelper.service

import com.graywatcher.sandbox.incidenthelper.jpa.IncidentEntity
import com.graywatcher.sandbox.incidenthelper.jpa.repo.IncidentRepository
import com.graywatcher.sandbox.incidenthelper.service.event.IncidentCreated
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class IncidentService(
    private val incidentRepository: IncidentRepository,
    private val eventPublisher: ApplicationEventPublisher
) {
    @Transactional
    fun create(
        ticket: String?,
        summary: String,
        description: String,
    ) : IncidentEntity {
        val entity = internalCreate(ticket, summary, description)

        return entity
    }

    @Transactional
    fun createIfAbsentByTicket(
        ticket: String,
        summary: String,
        description: String,
    ): IncidentEntity? {
        if (incidentRepository.existsByTicket(ticket)) {
            return null
        }

        val entity = internalCreate(ticket, summary, description)

        return entity
    }

    private fun internalCreate(
        ticket: String?,
        summary: String,
        description: String
    ): IncidentEntity {
        val entity = IncidentEntity(
            ticket = ticket,
            summary = summary,
            description = description
        ).let {
            incidentRepository.save(it)
        }

        eventPublisher.publishEvent(IncidentCreated(id = entity.id!!))

        return entity
    }

    @Transactional(readOnly = true)
    fun findAllNewestFirst(): List<IncidentEntity> =
        incidentRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))

}