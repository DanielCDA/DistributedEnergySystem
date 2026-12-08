package com.energia.consumernode;

import com.energia.common.SimClock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SimConfig {

    @Bean
    public SimClock simClock(@Value("${energia.sim.seconds-per-hour}") double secondsPerHour,
                             @Value("${energia.sim.fixed-hour}") double fixedHour) {
        return new SimClock(secondsPerHour, fixedHour);
    }
}
