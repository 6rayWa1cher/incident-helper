package com.graywatcher.sandbox.incidenthelper.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration

@Configuration
@EnableConfigurationProperties(IncidentSeedConfig.IncidentSeedProperties::class)
class IncidentSeedConfig {
    @ConfigurationProperties(prefix = "incidents")
    data class IncidentSeedProperties(
        val seed: List<SeedIncident> = emptyList(),
    ) {
        data class SeedIncident(
            val ticket: String,
            val summary: String,
            val description: String,
        )
    }
}
