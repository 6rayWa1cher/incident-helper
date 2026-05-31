package com.graywatcher.sandbox.incidenthelper.web

import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity
import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity.Status
import com.graywatcher.sandbox.incidenthelper.service.AgentService
import com.graywatcher.sandbox.incidenthelper.web.view.AgentQueryView
import jakarta.validation.constraints.Size
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Controller
class QueryController(
    private val agentService: AgentService,
) {
    // Full page (app root): toolbar + new-query form + the list of existing queries.
    @GetMapping("/")
    fun page(model: Model): String {
        model.addAttribute("queries", queries())
        return "queries"
    }

    // List fragment, polled by htmx once per second so status/progress updates appear live.
    @GetMapping("/queries/list")
    fun list(model: Model): String {
        model.addAttribute("queries", queries())
        return "queries :: list"
    }

    // Create a query and return the refreshed list fragment.
    @PostMapping("/queries")
    fun create(
        @RequestParam @Size(max = 4000) userPrompt: String,
        model: Model,
    ): String {
        agentService.createQuery(userPrompt = userPrompt)
        model.addAttribute("queries", queries())
        return "queries :: list"
    }

    private fun queries(): List<AgentQueryView> =
        agentService.findAllNewestFirst().map { it.toView() }
}

private val TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())

private fun AgentQueryEntity.toView(): AgentQueryView {
    val running = when (status) {
        Status.NEW, Status.PARSING, Status.SEARCHING, Status.ANALYZING -> true
        Status.COMPLETE, Status.ERROR -> false
    }
    return AgentQueryView(
        key = "${createdAt.epochSecond}-${createdAt.nano}",
        prompt = userPrompt,
        statusLabel = status.name.lowercase().replaceFirstChar { it.uppercase() },
        running = running,
        complete = status == Status.COMPLETE,
        error = status == Status.ERROR,
        progressPercent = status.progressPercent(),
        response = agentResponse,
        createdAt = TIMESTAMP.format(createdAt),
    )
}

// How much of the step circle is painted for each pipeline stage. Reaching a stage paints its
// quarter: queued shows an empty ring, then parse/search/analyze fill 25/50/75, and a finished
// query reads 100 (though COMPLETE/ERROR swap the ring for a check/cross, so 100 is rarely drawn).
// Explicit `when` instead of `ordinal` arithmetic so reordering Status cannot silently shift this.
private fun Status.progressPercent(): Int = when (this) {
    Status.NEW -> 0
    Status.PARSING -> 25
    Status.SEARCHING -> 50
    Status.ANALYZING -> 75
    Status.COMPLETE, Status.ERROR -> 100
}
