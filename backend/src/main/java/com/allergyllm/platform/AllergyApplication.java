package com.hnucm.allergy;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.hnucm.allergy.mapper")
public class AllergyApplication {

    public static void main(String[] args) {
        SpringApplication.run(AllergyApplication.class, args);
    }
}
