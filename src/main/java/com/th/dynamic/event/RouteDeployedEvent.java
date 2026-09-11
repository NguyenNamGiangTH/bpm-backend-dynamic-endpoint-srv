package com.th.dynamic.event;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RouteDeployedEvent {
    private UUID routeId;
    private String routeDefinition;
    private String nodeId;
    private Instant timestamp;
    private RouteAction action;
    private String endpointName;
    private String uri;
    private String httpMethod;

    public enum RouteAction {
        DEPLOY, UNDEPLOY, UPDATE
    }
}