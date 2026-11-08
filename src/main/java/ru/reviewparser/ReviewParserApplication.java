package ru.reviewparser;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ReviewParserApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReviewParserApplication.class, args);
    }
}
