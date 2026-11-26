package com.amundi.foa.pretrade.infrastructure;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class PreTradeCopilotApplication {

    public static void main(String[] args) {
        SpringApplication.run(PreTradeCopilotApplication.class, args);
    }
}
