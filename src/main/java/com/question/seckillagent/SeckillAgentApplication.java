package com.question.seckillagent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class SeckillAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(SeckillAgentApplication.class, args);
    }

}
