package com.graywatcher.sandbox.incidenthelper.jpa.repo

import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface AgentQueryRepository : JpaRepository<AgentQueryEntity, Long>