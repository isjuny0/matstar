package com.matstar;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;

@ConfigurationPropertiesScan
@EnableAsync
@SpringBootApplication
public class MatstarApplication {

    public static void main(String[] args) {
        SpringApplication.run(MatstarApplication.class, args);
    }
}
