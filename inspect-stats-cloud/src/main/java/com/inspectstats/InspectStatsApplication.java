package com.inspectstats;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Inspection Stats Cloud Service - application entry point.
 * <p>Spring Boot 3.x based, provides inspection report reception and stats capabilities.</p>
 */
@SpringBootApplication
@EnableScheduling
public class InspectStatsApplication {

    /**
     * Boots the Spring application.
     *
     * <p>Starts the embedded web server, runs {@code schema.sql} against the configured
     * database, and registers the scheduled tasks enabled by {@link EnableScheduling}.</p>
     *
     * @param args command-line arguments forwarded to Spring Boot
     *             (e.g. {@code --spring.profiles.active=postgres})
     */
    public static void main(String[] args) {
        SpringApplication.run(InspectStatsApplication.class, args);
    }
}
