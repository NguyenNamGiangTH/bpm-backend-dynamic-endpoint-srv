package com.th.dynamic.event;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RouteDefinitionMessage {
    private UUID routeId;
    private String routeDefinition;
    private RouteDeployedEvent.RouteAction action;
    private String nodeId;
    private Instant timestamp;
    private String endpointName;
    private String uri;
    private String httpMethod;
}