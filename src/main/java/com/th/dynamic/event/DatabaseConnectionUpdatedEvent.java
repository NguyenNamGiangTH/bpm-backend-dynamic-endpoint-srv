package com.th.dynamic.event;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DatabaseConnectionUpdatedEvent {
    private UUID connectionId;
    private String connectionName;
    private String action; // CREATED, UPDATED, DELETED, TESTED
    private String nodeId;
    private Instant timestamp;
}