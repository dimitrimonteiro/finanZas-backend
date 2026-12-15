package com.finanzas.finanzas.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Single injectable clock for "today"/"current month" decisions, so date
 * logic is testable with a fixed clock instead of depending on the JVM
 * default timezone.
 */
@Configuration
public class ClockConfig {

    public static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");

    @Bean
    public Clock clock() {
        return Clock.system(ZONA);
    }
}
