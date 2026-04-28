package com.researchos;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
@MapperScan("com.researchos.mapper")
public class ResearchOsApplication {
  public static void main(String[] args) {
    SpringApplication.run(ResearchOsApplication.class, args);
  }
}
