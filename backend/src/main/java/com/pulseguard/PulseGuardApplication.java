package com.pulseguard;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableResilientMethods
public class PulseGuardApplication {

    public static void main(String[] args) {
        SpringApplication.run(PulseGuardApplication.class, args);
    }
}
