package com.th.dynamic.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI dynamicEndpointOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Dynamic Endpoint Service API")
                        .description("Enterprise-grade dynamic endpoint management system built with Apache Camel and Spring Boot")
                        .version("v1.0.0"));
    }
}