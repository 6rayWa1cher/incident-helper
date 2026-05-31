package com.graywatcher.sandbox.incidenthelper.service

import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity
import com.graywatcher.sandbox.incidenthelper.jpa.repo.AgentQueryRepository
import com.graywatcher.sandbox.incidenthelper.service.event.AgentQueryCreated
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class AgentService(
    private val agentQueryRepository: AgentQueryRepository,
    private val eventPublisher: ApplicationEventPublisher,
) {
    @Transactional
    fun createQuery(
        userPrompt: String
    ) : AgentQueryEntity {
        val entity = AgentQueryEntity(
            userPrompt = userPrompt,
        ).let {
            agentQueryRepository.save(it)
        }

        eventPublisher.publishEvent(AgentQueryCreated(id = entity.id!!))

        return entity
    }

    @Transactional(readOnly = true)
    fun findAllNewestFirst(): List<AgentQueryEntity> =
        agentQueryRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))
}