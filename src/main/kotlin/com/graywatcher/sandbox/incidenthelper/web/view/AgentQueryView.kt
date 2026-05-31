package com.graywatcher.sandbox.incidenthelper.web.view

import com.graywatcher.sandbox.incidenthelper.jpa.AgentQueryEntity

// View model for the agent-queries page. `running`/`complete`/`error` drive which progress
// indicator the template shows; while running, `progressPercent` is how much of the step circle
// is painted (0/25/50/75 as the query advances through the pipeline). `key` is the stable,
// non-sequential DOM id for hx-preserve. `response` is the structured agent result (a JSON value
// object, not a JPA entity).
data class AgentQueryView(
    val key: String,
    val prompt: String,
    val statusLabel: String,
    val running: Boolean,
    val complete: Boolean,
    val error: Boolean,
    val progressPercent: Int,
    val response: AgentQueryEntity.AgentResponse?,
    val createdAt: String,
)
