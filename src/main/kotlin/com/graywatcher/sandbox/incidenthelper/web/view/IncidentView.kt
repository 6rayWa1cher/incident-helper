package com.graywatcher.sandbox.incidenthelper.web.view

// View model for the incidents page. Controllers must not hand JPA entities to templates,
// so timestamps are pre-formatted and `key` is a non-sequential, stable DOM id (derived from
// createdAt) used by hx-preserve to keep an expanded description open across the 1s polls.
data class IncidentView(
    val key: String,
    val ticket: String?,
    val summary: String,
    val description: String,
    val embedded: Boolean,
    val embeddedAt: String?,
    val createdAt: String,
)
