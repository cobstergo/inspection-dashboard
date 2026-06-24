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

    public static void main(String[] args) {
        SpringApplication.run(InspectStatsApplication.class, args);
    }
}
