package com.th.dynamic.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.camel.CamelContext;
import org.apache.camel.component.servlet.CamelHttpTransportServlet;
import org.apache.camel.spring.boot.CamelContextConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Camel Configuration for Dynamic Endpoint Service
 * Uses properties-based configuration for Camel 4.x compatibility
 */
@Configuration
@EnableAutoConfiguration
@Slf4j
public class CamelConfig {

    @Bean
    public CamelContextConfiguration camelContextConfiguration() {
        return new CamelContextConfiguration() {
            @Override
            public void beforeApplicationStart(CamelContext camelContext) {
                // Basic Camel context configuration
                camelContext.setStreamCaching(true);
                camelContext.setTracing(true); // Set to true for debugging
                camelContext.setUseMDCLogging(true);
                camelContext.setMessageHistory(false); // Disable for performance

                log.info("Camel context configured - REST configuration handled by properties");
            }

            @Override
            public void afterApplicationStart(CamelContext camelContext) {
                log.info("Camel context started successfully with {} routes",
                        camelContext.getRoutes().size());

                // Log current configuration
                try {
                    var restConfig = camelContext.getRestConfiguration();
                    log.info("REST component configured: {}", restConfig.getComponent());
                } catch (Exception e) {
                    log.debug("REST configuration details not available: {}", e.getMessage());
                }
            }
        };
    }

    @Bean
    public ServletRegistrationBean<CamelHttpTransportServlet> servletRegistrationBean() {
        // Register Camel servlet for handling dynamic endpoints
        ServletRegistrationBean<CamelHttpTransportServlet> servlet =
                new ServletRegistrationBean<>(new CamelHttpTransportServlet(), "/camel-api/*");

        servlet.setName("CamelServlet");
        servlet.setLoadOnStartup(1);

        // Configure servlet parameters
        servlet.addInitParameter("async-supported", "true");
        servlet.addInitParameter("executorService", "true");
        servlet.addInitParameter("matchOnUriPrefix", "true");

        // CORS support at servlet level
        servlet.addInitParameter("cors.enabled", "true");
        servlet.addInitParameter("cors.allowOrigin", "*");
        servlet.addInitParameter("cors.allowMethods", "GET,POST,PUT,DELETE,OPTIONS");
        servlet.addInitParameter("cors.allowHeaders", "Origin,X-Requested-With,Content-Type,Accept,Authorization");

        log.info("Camel servlet registered successfully at /camel-api/*");
        return servlet;
    }
}