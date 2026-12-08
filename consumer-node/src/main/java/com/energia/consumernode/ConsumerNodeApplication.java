package com.energia.consumernode;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class ConsumerNodeApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConsumerNodeApplication.class, args);
    }
}
