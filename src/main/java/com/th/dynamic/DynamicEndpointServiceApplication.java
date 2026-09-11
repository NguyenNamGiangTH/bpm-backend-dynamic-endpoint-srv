package com.th.dynamic;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@SpringBootApplication
@EnableKafka
@EnableScheduling
@EnableTransactionManagement
public class DynamicEndpointServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(DynamicEndpointServiceApplication.class, args);
    }

}
