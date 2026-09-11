package com.th.dynamic.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "dynamic_endpoints",
        uniqueConstraints = @UniqueConstraint(columnNames = {"uri", "http_method"}))
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DynamicEndpoint {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String endpointName;

    @Column(nullable = false, length = 255)
    private String uri;

    @Enumerated(EnumType.STRING)
    @Column(name = "http_method", nullable = false, length = 10)
    private HttpMethod httpMethod;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "route_definition", columnDefinition = "TEXT")
    private String routeDefinition;

    @Column(name = "sql_query", columnDefinition = "TEXT")
    private String sqlQuery;

    @Column(name = "database_connection_id")
    private UUID databaseConnectionId;

    @Column(name = "request_schema", columnDefinition = "TEXT")
    private String requestSchema;

    @Column(name = "response_schema", columnDefinition = "TEXT")
    private String responseSchema;

    @Column(name = "query_parameters", columnDefinition = "TEXT")
    private String queryParameters;

    @Column(name = "path_parameters", columnDefinition = "TEXT")
    private String pathParameters;

    @Column(name = "request_headers", columnDefinition = "TEXT")
    private String requestHeaders;

    @Column(name = "pre_processor", columnDefinition = "TEXT")
    private String preProcessor;

    @Column(name = "post_processor", columnDefinition = "TEXT")
    private String postProcessor;

    @Column(name = "error_handler", columnDefinition = "TEXT")
    private String errorHandler;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EndpointStatus status = EndpointStatus.INACTIVE;

    @Column(name = "cache_enabled")
    private Boolean cacheEnabled = false;

    @Column(name = "cache_duration_seconds")
    private Integer cacheDurationSeconds = 300;

    @Column(name = "rate_limit_enabled")
    private Boolean rateLimitEnabled = false;

    @Column(name = "rate_limit_requests_per_minute")
    private Integer rateLimitRequestsPerMinute = 60;

    @CreationTimestamp
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @Column(name = "version")
    private Integer version = 1;

    @Column(name = "is_latest")
    private Boolean isLatest = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "database_selection_strategy")
    private DatabaseSelectionStrategy databaseSelectionStrategy = DatabaseSelectionStrategy.STATIC;

    @Column(name = "database_selection_rule", columnDefinition = "TEXT")
    private String databaseSelectionRule; // JSON configuration

    public enum DatabaseSelectionStrategy {
        STATIC,           // Cố định 1 database
        RUNTIME,          // Chọn runtime dựa trên parameters
        HEADER_BASED,     // Dựa trên HTTP headers
        LOAD_BALANCE,     // Load balancing giữa nhiều DB
        CONDITIONAL,      // Điều kiện phức tạp
        TENANT_BASED      // Multi-tenant
    }

    public enum HttpMethod {
        GET, POST, PUT, DELETE, PATCH
    }

    public enum EndpointStatus {
        ACTIVE, INACTIVE, ERROR, TESTING, DEPLOYING
    }
}