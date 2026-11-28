package com.pipewise;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@MapperScan("com.pipewise.**.mapper")
public class PipeWiseApplication {
    public static void main(String[] args) {
        SpringApplication.run(PipeWiseApplication.class, args);
    }
}
