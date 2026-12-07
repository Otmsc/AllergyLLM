package com.hnucm.allergy;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@MapperScan("com.hnucm.allergy.mapper")
@EnableScheduling
public class AllergyApplication {

    public static void main(String[] args) {
        SpringApplication.run(AllergyApplication.class, args);
    }
}
