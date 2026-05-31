package com.graywatcher.sandbox.incidenthelper.service.llm

class AgentOutputValidationException(
    val outputType: String,
    val attempts: Int,
    val errors: List<String>,
) : RuntimeException(
    "Failed to obtain valid $outputType after $attempts attempt(s): $errors"
)
