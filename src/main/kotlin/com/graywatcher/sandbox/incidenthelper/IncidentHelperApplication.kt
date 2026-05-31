package com.graywatcher.sandbox.incidenthelper

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.data.jpa.repository.config.EnableJpaAuditing
import org.springframework.scheduling.annotation.EnableAsync

@SpringBootApplication
@EnableAsync
@EnableJpaAuditing
class IncidentHelperApplication

fun main(args: Array<String>) {
    runApplication<IncidentHelperApplication>(*args)
}
