package com.pipe3d;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class PipeVisualizationApplication {
    public static void main(String[] args) {
        SpringApplication.run(PipeVisualizationApplication.class, args);
    }
}
