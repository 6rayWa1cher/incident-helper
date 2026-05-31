package com.graywatcher.sandbox.incidenthelper.web

import com.graywatcher.sandbox.incidenthelper.jpa.IncidentEntity
import com.graywatcher.sandbox.incidenthelper.service.IncidentService
import com.graywatcher.sandbox.incidenthelper.web.view.IncidentView
import jakarta.validation.constraints.Size
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Controller
class IncidentController(
    private val incidentService: IncidentService,
) {
    // Full page: toolbar + new-incident form + the list of existing incidents.
    @GetMapping("/incidents")
    fun page(model: Model): String {
        model.addAttribute("incidents", incidents())
        return "incidents"
    }

    // List fragment, polled by htmx once per second to reflect new incidents and embedding status.
    @GetMapping("/incidents/list")
    fun list(model: Model): String {
        model.addAttribute("incidents", incidents())
        return "incidents :: list"
    }

    // Create an incident and return the refreshed list fragment.
    @PostMapping("/incidents")
    fun create(
        @RequestParam(required = false) @Size(max = 64) ticket: String?,
        @RequestParam @Size(max = 500) summary: String,
        @RequestParam @Size(max = 20000) description: String,
        model: Model,
    ): String {
        incidentService.create(
            ticket = ticket?.ifBlank { null },
            summary = summary,
            description = description,
        )
        model.addAttribute("incidents", incidents())
        return "incidents :: list"
    }

    private fun incidents(): List<IncidentView> =
        incidentService.findAllNewestFirst().map { it.toView() }
}

private val TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())

private fun IncidentEntity.toView() = IncidentView(
    key = "${createdAt.epochSecond}-${createdAt.nano}",
    ticket = ticket,
    summary = summary,
    description = description,
    embedded = embeddedAt != null,
    embeddedAt = embeddedAt?.let { TIMESTAMP.format(it) },
    createdAt = TIMESTAMP.format(createdAt),
)
