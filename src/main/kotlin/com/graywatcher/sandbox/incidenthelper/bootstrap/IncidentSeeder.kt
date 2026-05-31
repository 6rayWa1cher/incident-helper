package com.graywatcher.sandbox.incidenthelper.bootstrap

import com.graywatcher.sandbox.incidenthelper.config.IncidentSeedConfig
import com.graywatcher.sandbox.incidenthelper.service.IncidentService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.stereotype.Component


/**
 * Pre-populates example incidents from the incidents.seed config on startup. Each new
 * incident is created through IncidentService, which publishes IncidentCreated and so
 * reuses the existing async pipeline that embeds it into the vector store. Seeding is
 * idempotent by ticket, so restarts never duplicate rows.
 */
@Component
class IncidentSeeder(
    private val incidentService: IncidentService,
    private val seedProperties: IncidentSeedConfig.IncidentSeedProperties,
) : ApplicationRunner {

    override fun run(args: ApplicationArguments) {
        var seeded = 0
        var skipped = 0
        for (seed in seedProperties.seed) {
            val created = incidentService.createIfAbsentByTicket(
                ticket = seed.ticket,
                summary = seed.summary,
                description = seed.description,
            )

            if (created != null) seeded++ else skipped++
        }

        logger.info {
            "Incident seeding complete: $seeded created, $skipped already present " +
                "(${seedProperties.seed.size} configured)"
        }
    }

    companion object {
        private val logger = KotlinLogging.logger {}
    }
}
