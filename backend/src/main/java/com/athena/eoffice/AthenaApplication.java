package com.athena.eoffice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Athena — e-Office Productivity & Employee Engagement Platform
 * Main Spring Boot entry point.
 */
@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication
public class AthenaApplication {

    public static void main(String[] args) {
        SpringApplication.run(AthenaApplication.class, args);
    }
}
