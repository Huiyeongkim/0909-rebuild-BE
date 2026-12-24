package com.gonggugonggu;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class GongguApplication {

    public static void main(String[] args) {
        SpringApplication.run(GongguApplication.class, args);
    }
}
