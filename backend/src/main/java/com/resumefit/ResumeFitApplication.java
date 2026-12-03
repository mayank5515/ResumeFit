package com.resumefit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ResumeFitApplication {

    public static void main(String[] args) {
        SpringApplication.run(ResumeFitApplication.class, args);
    }
}
