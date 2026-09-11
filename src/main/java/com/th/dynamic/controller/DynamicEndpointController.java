package com.th.dynamic.controller;

import com.th.dynamic.dto.*;
import com.th.dynamic.service.DynamicEndpointService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/dynamic-endpoints")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Dynamic Endpoints", description = "APIs for managing dynamic endpoints")
public class DynamicEndpointController {

    private final DynamicEndpointService dynamicEndpointService;

    @Operation(summary = "Create new dynamic endpoint", description = "Create a new dynamic endpoint configuration")
    @PostMapping
    public ResponseEntity<ApiResponse<DynamicEndpointDto>> createEndpoint(
            @Valid @RequestBody CreateDynamicEndpointRequest request) {

        log.info("Creating dynamic endpoint: {}", request.getEndpointName());
        DynamicEndpointDto endpoint = dynamicEndpointService.createEndpoint(request);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(endpoint, "Dynamic endpoint created successfully"));
    }

    @Operation(summary = "Get all dynamic endpoints", description = "Retrieve all dynamic endpoints with pagination")
    @GetMapping
    public ResponseEntity<ApiResponse<Page<DynamicEndpointDto>>> getAllEndpoints(
            @Parameter(description = "Pagination parameters") Pageable pageable,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String httpMethod) {

        Page<DynamicEndpointDto> endpoints = dynamicEndpointService.getAllEndpoints(pageable, status, httpMethod);
        return ResponseEntity.ok(ApiResponse.success(endpoints));
    }

    @Operation(summary = "Get dynamic endpoint by ID", description = "Retrieve a specific dynamic endpoint")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<DynamicEndpointDto>> getEndpointById(
            @Parameter(description = "Endpoint ID") @PathVariable UUID id) {

        DynamicEndpointDto endpoint = dynamicEndpointService.getEndpointById(id);
        return ResponseEntity.ok(ApiResponse.success(endpoint));
    }

    @Operation(summary = "Update dynamic endpoint", description = "Update an existing dynamic endpoint")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<DynamicEndpointDto>> updateEndpoint(
            @Parameter(description = "Endpoint ID") @PathVariable UUID id,
            @Valid @RequestBody CreateDynamicEndpointRequest request) {

        log.info("Updating dynamic endpoint: {}", id);
        DynamicEndpointDto endpoint = dynamicEndpointService.updateEndpoint(id, request);

        return ResponseEntity.ok(ApiResponse.success(endpoint, "Dynamic endpoint updated successfully"));
    }

    @Operation(summary = "Delete dynamic endpoint", description = "Delete a dynamic endpoint and undeploy its route")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteEndpoint(
            @Parameter(description = "Endpoint ID") @PathVariable UUID id) {

        log.info("Deleting dynamic endpoint: {}", id);
        dynamicEndpointService.deleteEndpoint(id);

        return ResponseEntity.ok(ApiResponse.success(null, "Dynamic endpoint deleted successfully"));
    }

    @Operation(summary = "Deploy endpoint", description = "Deploy dynamic endpoint as Camel route")
    @PostMapping("/{id}/deploy")
    public ResponseEntity<ApiResponse<String>> deployEndpoint(
            @Parameter(description = "Endpoint ID") @PathVariable UUID id) {

        log.info("Deploying dynamic endpoint: {}", id);
        String routeId = dynamicEndpointService.deployEndpoint(id);

        return ResponseEntity.ok(ApiResponse.success(routeId, "Endpoint deployed successfully"));
    }

    @Operation(summary = "Undeploy endpoint", description = "Undeploy dynamic endpoint route")
    @PostMapping("/{id}/undeploy")
    public ResponseEntity<ApiResponse<Void>> undeployEndpoint(
            @Parameter(description = "Endpoint ID") @PathVariable UUID id) {

        log.info("Undeploying dynamic endpoint: {}", id);
        dynamicEndpointService.undeployEndpoint(id);

        return ResponseEntity.ok(ApiResponse.success(null, "Endpoint undeployed successfully"));
    }

    @Operation(summary = "Test endpoint", description = "Test dynamic endpoint with sample data")
    @PostMapping("/{id}/test")
    public ResponseEntity<ApiResponse<TestEndpointResponse>> testEndpoint(
            @Parameter(description = "Endpoint ID") @PathVariable UUID id,
            @RequestBody(required = false) TestEndpointRequest testRequest) {

        log.info("Testing dynamic endpoint: {}", id);
        TestEndpointResponse response = dynamicEndpointService.testEndpoint(id, testRequest);

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @Operation(summary = "Get endpoint status", description = "Get current status of dynamic endpoint")
    @GetMapping("/{id}/status")
    public ResponseEntity<ApiResponse<String>> getEndpointStatus(
            @Parameter(description = "Endpoint ID") @PathVariable UUID id) {

        String status = dynamicEndpointService.getEndpointStatus(id);
        return ResponseEntity.ok(ApiResponse.success(status));
    }

    @Operation(summary = "Get active endpoints", description = "Retrieve all currently active endpoints")
    @GetMapping("/active")
    public ResponseEntity<ApiResponse<List<DynamicEndpointDto>>> getActiveEndpoints() {

        List<DynamicEndpointDto> endpoints = dynamicEndpointService.getActiveEndpoints();
        return ResponseEntity.ok(ApiResponse.success(endpoints));
    }

    @Operation(summary = "Bulk deploy endpoints", description = "Deploy multiple endpoints at once")
    @PostMapping("/bulk-deploy")
    public ResponseEntity<ApiResponse<List<String>>> bulkDeployEndpoints(
            @RequestBody List<UUID> endpointIds) {

        log.info("Bulk deploying {} endpoints", endpointIds.size());
        List<String> routeIds = dynamicEndpointService.bulkDeployEndpoints(endpointIds);

        return ResponseEntity.ok(ApiResponse.success(routeIds, "Endpoints deployed successfully"));
    }

    @Operation(summary = "Get endpoints by database connection", description = "Get all endpoints using specific database connection")
    @GetMapping("/by-connection/{connectionId}")
    public ResponseEntity<ApiResponse<List<DynamicEndpointDto>>> getEndpointsByConnection(
            @Parameter(description = "Database Connection ID") @PathVariable UUID connectionId) {

        List<DynamicEndpointDto> endpoints = dynamicEndpointService.getEndpointsByDatabaseConnection(connectionId);
        return ResponseEntity.ok(ApiResponse.success(endpoints));
    }

    @Operation(summary = "Validate endpoint configuration", description = "Validate endpoint configuration without creating")
    @PostMapping("/validate")
    public ResponseEntity<ApiResponse<Boolean>> validateEndpoint(
            @Valid @RequestBody CreateDynamicEndpointRequest request) {

        boolean isValid = dynamicEndpointService.validateEndpointConfiguration(request);
        String message = isValid ? "Endpoint configuration is valid" : "Endpoint configuration has errors";

        return ResponseEntity.ok(ApiResponse.success(isValid, message));
    }
}