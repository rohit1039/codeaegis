package com.codeaegis.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class CodeAegisBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(CodeAegisBackendApplication.class, args);
    }

}