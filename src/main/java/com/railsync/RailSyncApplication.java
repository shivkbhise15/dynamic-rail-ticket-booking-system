package com.railsync;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class RailSyncApplication {
    public static void main(String[] args) {
        SpringApplication.run(RailSyncApplication.class, args);
    }
}
