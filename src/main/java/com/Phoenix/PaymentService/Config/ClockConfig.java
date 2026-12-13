package com.Phoenix.PaymentService.Config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {

    // Injecting a Clock makes time-dependent logic (link expiry) testable.
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
