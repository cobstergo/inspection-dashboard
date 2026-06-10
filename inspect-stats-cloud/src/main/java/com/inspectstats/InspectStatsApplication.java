package com.inspectstats;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 巡检项统计运营系统 - 云端服务启动类。
 * <p>基于 Spring Boot 3.x，提供巡检项上报接收和统计运营能力。</p>
 */
@SpringBootApplication
@EnableScheduling
public class InspectStatsApplication {

    public static void main(String[] args) {
        SpringApplication.run(InspectStatsApplication.class, args);
    }
}
