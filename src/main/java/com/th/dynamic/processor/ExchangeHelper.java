package com.th.dynamic.processor;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.Exchange;
import org.springframework.stereotype.Component;

/**
 * ExchangeHelper - Standalone class for JavaScript-Java communication
 * Separated from ScriptableProcessor to fix GraalVM compatibility issues
 * GraalVM can access public methods of standalone classes better than inner classes
 */
@Slf4j
@Component
public class ExchangeHelper {
    private Exchange exchange;
    private final ObjectMapper objectMapper;

    // Default constructor for Spring
    public ExchangeHelper() {
        this.objectMapper = new ObjectMapper();
    }

    // Constructor with Exchange
    public ExchangeHelper(Exchange exchange) {
        this.exchange = exchange;
        this.objectMapper = new ObjectMapper();
    }

    // Method to set the current exchange (for reuse)
    public void setExchange(Exchange exchange) {
        this.exchange = exchange;
    }

    /**
     * Set property from JavaScript with JSON value
     * @param key Property key
     * @param jsonValue JSON string value
     */
    public void setPropertyFromJS(String key, String jsonValue) {
        try {
            if (exchange == null) {
                log.error("Exchange is null, cannot set property");
                return;
            }

            @SuppressWarnings("unchecked")
            Object value = objectMapper.readValue(jsonValue, Object.class);
            exchange.setProperty(key, value);
            log.debug("Property set successfully via JS: {} = {}", key, value);
        } catch (Exception e) {
            log.warn("Failed to parse JSON for property {}, setting as string: {}", key, e.getMessage());
            if (exchange != null) {
                exchange.setProperty(key, jsonValue);
            }
        }
    }

    /**
     * Alternative method to set property directly without JSON parsing
     * @param key Property key
     * @param value Direct value
     */
    public void setPropertyDirect(String key, Object value) {
        if (exchange == null) {
            log.error("Exchange is null, cannot set property");
            return;
        }
        exchange.setProperty(key, value);
        log.debug("Property set directly: {} = {}", key, value);
    }

    /**
     * Get property as JSON string
     * @param key Property key
     * @return JSON string or null
     */
    public String getPropertyAsString(String key) {
        if (exchange == null) {
            log.error("Exchange is null, cannot get property");
            return null;
        }

        Object value = exchange.getProperty(key);
        if (value == null) return null;

        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            log.warn("Failed to serialize property {} to JSON: {}", key, e.getMessage());
            return String.valueOf(value);
        }
    }

    /**
     * Get property as Object
     * @param key Property key
     * @return Property value or null
     */
    public Object getProperty(String key) {
        if (exchange == null) {
            log.error("Exchange is null, cannot get property");
            return null;
        }
        return exchange.getProperty(key);
    }

    /**
     * Set message body from JavaScript with JSON value
     * @param jsonValue JSON string value
     */
    public void setBodyFromJS(String jsonValue) {
        if (exchange == null) {
            log.error("Exchange is null, cannot set body");
            return;
        }

        try {
            Object parsedValue = objectMapper.readValue(jsonValue, Object.class);
            exchange.getIn().setBody(parsedValue);
            log.debug("Body set successfully from JS");
        } catch (Exception e) {
            log.warn("Failed to parse JSON for body, setting as string: {}", e.getMessage());
            exchange.getIn().setBody(jsonValue);
        }
    }

    /**
     * Set message body directly
     * @param body Body object
     */
    public void setBody(Object body) {
        if (exchange == null) {
            log.error("Exchange is null, cannot set body");
            return;
        }
        exchange.getIn().setBody(body);
        log.debug("Body set directly");
    }

    /**
     * Get message body
     * @return Body object or null
     */
    public Object getBody() {
        if (exchange == null) {
            log.error("Exchange is null, cannot get body");
            return null;
        }
        return exchange.getIn().getBody();
    }

    /**
     * Get message body as JSON string
     * @return JSON string or null
     */
    public String getBodyAsString() {
        if (exchange == null) {
            log.error("Exchange is null, cannot get body");
            return null;
        }

        Object body = exchange.getIn().getBody();
        if (body == null) return null;

        try {
            return objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            log.warn("Failed to serialize body to JSON: {}", e.getMessage());
            return String.valueOf(body);
        }
    }

    /**
     * Set header value
     * @param key Header key
     * @param value Header value
     */
    public void setHeader(String key, Object value) {
        if (exchange == null) {
            log.error("Exchange is null, cannot set header");
            return;
        }
        exchange.getIn().setHeader(key, value);
        log.debug("Header set: {} = {}", key, value);
    }

    /**
     * Get header value
     * @param key Header key
     * @return Header value or null
     */
    public Object getHeader(String key) {
        if (exchange == null) {
            log.error("Exchange is null, cannot get header");
            return null;
        }
        return exchange.getIn().getHeader(key);
    }

    /**
     * Get header value as String
     * @param key Header key
     * @return Header value as String or null
     */
    public String getHeaderAsString(String key) {
        if (exchange == null) {
            log.error("Exchange is null, cannot get header");
            return null;
        }

        Object value = exchange.getIn().getHeader(key);
        if (value == null) return null;

        return String.valueOf(value);
    }

    /**
     * Check if exchange is set
     * @return true if exchange is not null
     */
    public boolean hasExchange() {
        return exchange != null;
    }

    /**
     * Utility method to parse JSON string
     * @param jsonString JSON string
     * @return Parsed object or original string if parsing fails
     */
    public Object parseJson(String jsonString) {
        try {
            return objectMapper.readValue(jsonString, Object.class);
        } catch (Exception e) {
            log.warn("Failed to parse JSON: {}", e.getMessage());
            return jsonString;
        }
    }

    /**
     * Utility method to convert object to JSON string
     * @param obj Object to convert
     * @return JSON string or toString if conversion fails
     */
    public String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            log.warn("Failed to convert to JSON: {}", e.getMessage());
            return String.valueOf(obj);
        }
    }
}