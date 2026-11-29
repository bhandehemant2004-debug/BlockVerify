package com.blockverify;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point for the BlockVerify Spring Boot application.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class BlockverifyApplication {

    public static void main(String[] args) {
        SpringApplication.run(BlockverifyApplication.class, args);
    }
}
