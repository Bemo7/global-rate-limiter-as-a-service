package com.bemojr.rate_limiter_service.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {
    @Bean
    Clock clock() {
        // Enforces UTC globally across your application business logic
        return Clock.systemUTC();
    }
}
