package com.lastcrumb;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LastCrumbApplication {

    public static void main(String[] args) {
        SpringApplication.run(LastCrumbApplication.class, args);
    }
}
