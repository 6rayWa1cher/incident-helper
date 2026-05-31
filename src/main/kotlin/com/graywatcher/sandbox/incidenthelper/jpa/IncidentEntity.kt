package com.graywatcher.sandbox.incidenthelper.jpa

import jakarta.persistence.*
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import java.time.Instant
import java.util.*

@Entity
@Table(name = "incident")
class IncidentEntity(
    @Id
    @GeneratedValue
    var id: UUID? = null,

    @Column
    var ticket: String? = null,

    @Column(nullable = false)
    var summary: String,

    @Column(nullable = false)
    var description: String,

    @Column
    var embeddedAt: Instant? = null,

    @CreatedDate
    @Column(nullable = false)
    var createdAt: Instant = Instant.now(),

    @LastModifiedDate
    @Column(nullable = false)
    var updatedAt: Instant = Instant.now(),
)