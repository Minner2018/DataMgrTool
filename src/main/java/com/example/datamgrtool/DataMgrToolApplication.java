package com.example.datamgrtool;

import com.example.datamgrtool.config.StorageProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(StorageProperties.class)
public class DataMgrToolApplication {

    public static void main(String[] args) {
        SpringApplication.run(DataMgrToolApplication.class, args);
    }

}
