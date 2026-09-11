package com.th.dynamic.processor;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import org.springframework.stereotype.Component;

/**
 * Processor để đảm bảo response được serialize thành JSON đúng cách
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class JsonResponseProcessor implements Processor {

    private final ObjectMapper objectMapper;

    @Override
    public void process(Exchange exchange) throws Exception {
        Object body = exchange.getIn().getBody();

        // Log original body for debugging
        log.debug("Processing response body: {}", body);
        log.debug("Body class: {}", body != null ? body.getClass().getSimpleName() : "null");

        if (body != null) {
            try {
                // Convert to JSON string để đảm bảo proper serialization
                String jsonResponse = objectMapper.writeValueAsString(body);

                // Set JSON response
                exchange.getIn().setBody(jsonResponse);
                exchange.getIn().setHeader("Content-Type", "application/json; charset=UTF-8");

                log.debug("Successfully serialized response to JSON. Length: {} chars", jsonResponse.length());
                log.debug("JSON Response: {}", jsonResponse);

            } catch (Exception e) {
                log.error("Failed to serialize response to JSON: {}", e.getMessage(), e);

                // Fallback: set error response
                String errorResponse = String.format(
                        "{\"error\":\"Failed to serialize response\",\"message\":\"%s\",\"originalBody\":\"%s\"}",
                        e.getMessage().replace("\"", "\\\""),
                        body.toString().replace("\"", "\\\"")
                );

                exchange.getIn().setBody(errorResponse);
                exchange.getIn().setHeader("Content-Type", "application/json; charset=UTF-8");
                exchange.getIn().setHeader(Exchange.HTTP_RESPONSE_CODE, 500);
            }
        } else {
            // Empty response
            log.debug("Empty response body, returning empty JSON array");
            exchange.getIn().setBody("[]");
            exchange.getIn().setHeader("Content-Type", "application/json; charset=UTF-8");
        }
    }
}