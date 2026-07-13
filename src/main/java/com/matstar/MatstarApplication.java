package com.matstar;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@ConfigurationPropertiesScan
@SpringBootApplication
public class MatstarApplication {

    public static void main(String[] args) {
        SpringApplication.run(MatstarApplication.class, args);
    }
}
