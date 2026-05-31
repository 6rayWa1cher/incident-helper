package com.graywatcher.sandbox.incidenthelper.service.llm

sealed interface ValidationResult {
    data object Valid : ValidationResult

    data class Invalid(val errors: List<String>) : ValidationResult

    companion object {
        fun build(errors: List<String>): ValidationResult =
            if (errors.isEmpty()) Valid else Invalid(errors)
    }
}
