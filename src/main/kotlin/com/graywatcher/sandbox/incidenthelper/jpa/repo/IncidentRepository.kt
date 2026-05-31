package com.graywatcher.sandbox.incidenthelper.jpa.repo

import com.graywatcher.sandbox.incidenthelper.jpa.IncidentEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface IncidentRepository : JpaRepository<IncidentEntity, UUID> {
    fun existsByTicket(ticket: String): Boolean
}