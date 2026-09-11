package com.th.dynamic.event;

import lombok.*;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfigurationChangeEvent {
    private String type; // ENDPOINT_CREATED, ENDPOINT_UPDATED, etc.
    private String payload;
    private String nodeId;
    private Instant timestamp;

    @SuppressWarnings("unchecked")
    public <T> T getPayload(Class<T> clazz) {
        // Implementation for deserializing payload
        return (T) payload;
    }
}