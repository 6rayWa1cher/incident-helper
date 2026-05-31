package com.graywatcher.sandbox.incidenthelper.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration

@Configuration
@EnableConfigurationProperties(AgentConfig.AgentProperties::class)
class AgentConfig {
    @ConfigurationProperties(prefix = "agent")
    data class AgentProperties(
        val services: List<Service>,
        val systemDescription: String,
        val prepopulateIncidentsCount: Int,
        val maxLlmAttempts: Int = 3,
    ) {
        data class Service(
            val name: String,
            val description: String? = null
        )
    }
}