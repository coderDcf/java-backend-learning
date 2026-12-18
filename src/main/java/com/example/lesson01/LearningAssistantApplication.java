package com.example.lesson01;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class LearningAssistantApplication {
    public static void main(String[] args) {
        SpringApplication.run(LearningAssistantApplication.class, args);
    }
}
