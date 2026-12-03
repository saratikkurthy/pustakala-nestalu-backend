package com.sarat.bookrequest;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class BookRequestApplication {

    public static void main(String[] args) {
        SpringApplication.run(BookRequestApplication.class, args);
    }
}
