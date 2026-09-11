package com.th.dynamic.service;

import com.th.dynamic.dto.*;
import com.th.dynamic.entity.DatabaseConnection;
import com.th.dynamic.event.DatabaseConnectionUpdatedEvent;
import com.th.dynamic.exception.EntityNotFoundException;
import com.th.dynamic.mapper.DatabaseConnectionMapper;
import com.th.dynamic.repository.DatabaseConnectionRepository;
import com.th.dynamic.utils.DatabasePasswordEncoder;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class DatabaseConnectionService {

    private final DatabaseConnectionRepository repository;
    private final DatabaseConnectionMapper mapper;  // ← FIXED: Now this will resolve
    private final DatabasePasswordEncoder passwordEncoder;
    private final RedisTemplate<String, Object> redisTemplate;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final NodeService nodeService;

    private final Map<String, HikariDataSource> localConnectionPool = new ConcurrentHashMap<>();

    public DatabaseConnectionDto createConnection(CreateDatabaseConnectionRequest request) {
        if (repository.existsByConnectionName(request.getConnectionName())) {
            throw new IllegalArgumentException("Connection name already exists");
        }

        DatabaseConnection entity = DatabaseConnection.builder()
                .connectionName(request.getConnectionName())
                .databaseType(request.getDatabaseType())
                .driverClassName(request.getDatabaseType().getDefaultDriverClass())
                .jdbcUrl(request.getJdbcUrl())
                .username(request.getUsername())
                .encryptedPassword(passwordEncoder.encode(request.getPassword()))
                .maxPoolSize(request.getMaxPoolSize())
                .minIdle(request.getMinIdle())
                .connectionTimeout(request.getConnectionTimeout())
                .testQuery(StringUtils.isNotBlank(request.getTestQuery()) ?
                        request.getTestQuery() :
                        request.getDatabaseType().getDefaultTestQuery())
                .description(request.getDescription())
                .status(DatabaseConnection.ConnectionStatus.INACTIVE)
                .createdAt(LocalDateTime.now())
                .createdBy("system") // or get from security context
                .build();

        DatabaseConnection saved = repository.save(entity);

        // Publish creation event
        publishConnectionEvent(saved.getId(), saved.getConnectionName(), "CREATED");

        DatabaseConnectionDto dto = mapper.toDto(saved);  // ← FIXED: toDto method now works
        return dto;
    }

    @Transactional(readOnly = true)
    public List<DatabaseConnectionDto> getAllConnections() {
        return repository.findAll().stream()
                .map(mapper::toDto)  // ← FIXED: toDto method now works
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public DatabaseConnectionDto getConnectionById(UUID id) {
        return repository.findById(id)
                .map(mapper::toDto)  // ← FIXED: toDto method now works
                .orElseThrow(() -> new EntityNotFoundException("Connection not found"));  // ← FIXED: EntityNotFoundException now resolves
    }

//    public DatabaseConnectionDto updateConnection(UUID id, UpdateDatabaseConnectionRequest request) {
//        log.info("Updating database connection: {}", id);
//
//        DatabaseConnection existing = repository.findById(id)
//                .orElseThrow(() -> new EntityNotFoundException("Connection not found"));
//
//        // Close existing connection pool if active
//        closeConnectionPool(id);
//
//        // Update entity fields
//        existing.setConnectionName(request.getConnectionName());
//        existing.setDatabaseType(request.getDatabaseType());
//        existing.setDriverClassName(request.getDatabaseType().getDefaultDriverClass());
//        existing.setJdbcUrl(request.getJdbcUrl());
//        existing.setUsername(request.getUsername());
//
//        // Only update password if provided
//        if (request.getPassword() != null && !request.getPassword().trim().isEmpty()) {
//            existing.setEncryptedPassword(passwordEncoder.encode(request.getPassword()));
//        }
//
//        existing.setMaxPoolSize(request.getMaxPoolSize());
//        existing.setMinIdle(request.getMinIdle());
//        existing.setConnectionTimeout(request.getConnectionTimeout());
//        existing.setTestQuery(StringUtils.isNotBlank(request.getTestQuery()) ?
//                request.getTestQuery() :
//                request.getDatabaseType().getDefaultTestQuery());
//        existing.setDescription(request.getDescription());
//        existing.setStatus(DatabaseConnection.ConnectionStatus.INACTIVE);
//        existing.setUpdatedAt(LocalDateTime.now());
//
//        DatabaseConnection saved = repository.save(existing);
//
//        // Invalidate cache if using Redis
//        String cacheKey = "db-connection:" + id;
//        try {
//            redisTemplate.delete(cacheKey);
//        } catch (Exception e) {
//            log.debug("Could not invalidate cache: {}", e.getMessage());
//        }
//
//        // Publish update event
//        publishConnectionEvent(id, saved.getConnectionName(), "UPDATED");
//
//        return mapper.toDto(saved);
//    }

    public void deleteConnection(UUID id) {
        if (!repository.existsById(id)) {
            throw new EntityNotFoundException("Connection not found");  // ← FIXED
        }

        closeConnectionPool(id);

        // Invalidate cache
        String cacheKey = "db-connection:" + id;
        redisTemplate.delete(cacheKey);

        repository.deleteById(id);

        // Publish delete event
        publishConnectionEvent(id, null, "DELETED");
    }

    /**
     * Test database connection
     */
    public TestConnectionResponse testConnection(UUID connectionId) {
        DatabaseConnection connection = repository.findById(connectionId)
                .orElseThrow(() -> new EntityNotFoundException("Connection not found"));  // ← FIXED

        return testConnection(connection);
    }

    /**
     * Test connection with connection object
     */
    private TestConnectionResponse testConnection(DatabaseConnection connection) {
        long startTime = System.currentTimeMillis();

        try {
            HikariConfig config = createHikariConfig(mapper.toDto(connection));  // ← FIXED

            try (HikariDataSource dataSource = new HikariDataSource(config);
                 Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery(connection.getTestQuery())) {

                long responseTime = System.currentTimeMillis() - startTime;

                // Update connection test result
                connection.setLastTestedAt(LocalDateTime.now());
                connection.setLastTestResult("SUCCESS");
                connection.setStatus(DatabaseConnection.ConnectionStatus.ACTIVE);
                repository.save(connection);

                return TestConnectionResponse.builder()
                        .success(true)
                        .message("Connection test successful")
                        .responseTimeMs(responseTime)
                        .testedAt(LocalDateTime.now())
                        .metadata(Map.of(
                                "databaseType", connection.getDatabaseType().toString(),
                                "jdbcUrl", connection.getJdbcUrl()
                        ))
                        .build();
            }

        } catch (Exception e) {
            long responseTime = System.currentTimeMillis() - startTime;

            // Update connection test result
            connection.setLastTestedAt(LocalDateTime.now());
            connection.setLastTestResult("FAILED: " + e.getMessage());
            connection.setStatus(DatabaseConnection.ConnectionStatus.ERROR);
            repository.save(connection);

            return TestConnectionResponse.builder()
                    .success(false)
                    .message("Connection test failed: " + e.getMessage())
                    .responseTimeMs(responseTime)
                    .testedAt(LocalDateTime.now())
                    .build();
        }
    }

    /**
     * Get DataSource for a connection
     */
    public HikariDataSource getDataSource(UUID connectionId) {
        String nodeKey = nodeService.getNodeId() + ":" + connectionId;

        return localConnectionPool.computeIfAbsent(nodeKey, key -> {
            DatabaseConnectionDto dto = getConnectionById(connectionId);
            return new HikariDataSource(createHikariConfig(dto));
        });
    }

    /**
     * Get active connections
     */
    public List<DatabaseConnectionDto> getActiveConnections() {
        return repository.findByStatus(DatabaseConnection.ConnectionStatus.ACTIVE)
                .stream()
                .map(mapper::toDto)  // ← FIXED
                .collect(Collectors.toList());
    }

    private HikariConfig createHikariConfig(DatabaseConnectionDto dto) {
        HikariConfig config = new HikariConfig();
        config.setDriverClassName(dto.getDatabaseType().getDefaultDriverClass());
        config.setJdbcUrl(dto.getJdbcUrl());
        config.setUsername(dto.getUsername());
        String decryptedPassword = getDecryptedPassword(dto.getId());
        config.setPassword(decryptedPassword);
        config.setMaximumPoolSize(dto.getMaxPoolSize());
        config.setMinimumIdle(dto.getMinIdle());
        config.setConnectionTimeout(dto.getConnectionTimeout());
        config.setConnectionTestQuery(dto.getTestQuery());
        config.setPoolName("HikariPool-" + dto.getConnectionName() + "-" + nodeService.getNodeId());
        return config;
    }

    private void publishConnectionEvent(UUID connectionId, String connectionName, String action) {
        DatabaseConnectionUpdatedEvent event = DatabaseConnectionUpdatedEvent.builder()
                .connectionId(connectionId)
                .connectionName(connectionName)
                .action(action)
                .nodeId(nodeService.getNodeId())
                .timestamp(Instant.now())
                .build();

        kafkaTemplate.send("connection-events", event);
        eventPublisher.publishEvent(event);
    }

    private void closeConnectionPool(UUID connectionId) {
        String nodeKey = nodeService.getNodeId() + ":" + connectionId;
        HikariDataSource dataSource = localConnectionPool.remove(nodeKey);
        if (dataSource != null) {
            dataSource.close();
            log.debug("Closed connection pool for connection: {}", connectionId);
        }
    }

    public DatabaseConnectionDto getConnectionByName(String connectionName) {
        log.debug("Getting database connection by name: {}", connectionName);

        // Try cache first
        String cacheKey = "db-connection-name:" + connectionName;
        DatabaseConnectionDto cached = (DatabaseConnectionDto) redisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            return cached;
        }

        // Load from database
        Optional<DatabaseConnection> connectionOpt = repository.findByConnectionName(connectionName);
        if (connectionOpt.isEmpty()) {
            return null;  // Return null instead of throwing exception for this method
        }

        DatabaseConnectionDto dto = mapper.toDto(connectionOpt.get());

        // Cache for future use
        redisTemplate.opsForValue().set(cacheKey, dto, Duration.ofMinutes(30));

        return dto;
    }

    private String getDecryptedPassword(UUID connectionId) {
        DatabaseConnection entity = repository.findById(connectionId)
                .orElseThrow(() -> new EntityNotFoundException("Connection not found: " + connectionId));

        if (entity.getEncryptedPassword() == null || entity.getEncryptedPassword().trim().isEmpty()) {
            throw new IllegalStateException("No encrypted password found for connection: " + connectionId);
        }

        try {
            return passwordEncoder.decode(entity.getEncryptedPassword());
        } catch (Exception e) {
            log.error("Failed to decrypt password for connection: {}", connectionId, e);
            throw new RuntimeException("Failed to decrypt database password", e);
        }
    }

    //  THÊM MỚI: Get connections với pagination và filters
    @Transactional(readOnly = true)
    public Page<DatabaseConnectionDto> getAllConnectionsWithFilters(
            Pageable pageable,
            String connectionName,
            String status,
            String databaseType) {

        log.debug("Getting connections with filters - connectionName: {}, status: {}, databaseType: {}",
                connectionName, status, databaseType);

        // Option 1: Sử dụng JPA Specification cho dynamic filtering
        Specification<DatabaseConnection> spec = createSpecification(connectionName, status, databaseType);
        Page<DatabaseConnection> entityPage = repository.findAll(spec, pageable);

        return entityPage.map(mapper::toDto);

        // Option 2: Sử dụng custom query method (alternative approach)
        /*
        DatabaseConnection.ConnectionStatus statusEnum = null;
        if (StringUtils.hasText(status)) {
            try {
                statusEnum = DatabaseConnection.ConnectionStatus.valueOf(status.toUpperCase());
            } catch (IllegalArgumentException e) {
                log.warn("Invalid status filter: {}", status);
            }
        }

        Page<DatabaseConnection> entityPage = repository.findWithFilters(
            connectionName, statusEnum, databaseType, pageable);
        return entityPage.map(mapper::toDto);
        */
    }

    //  THÊM MỚI: Create JPA Specification cho dynamic filtering
    private Specification<DatabaseConnection> createSpecification(String connectionName, String status, String databaseType) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Filter by connection name (contains search)
            if (StringUtils.isNotBlank(connectionName)) {
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(root.get("connectionName")),
                        "%" + connectionName.toLowerCase() + "%"
                ));
            }

            // Filter by status
            if (StringUtils.isNotBlank(status)) {
                try {
                    DatabaseConnection.ConnectionStatus statusEnum =
                            DatabaseConnection.ConnectionStatus.valueOf(status.toUpperCase());
                    predicates.add(criteriaBuilder.equal(root.get("status"), statusEnum));
                } catch (IllegalArgumentException e) {
                    log.warn("Invalid status filter: {}", status);
                }
            }

            // Filter by database type (contains search)
            if (StringUtils.isNotBlank(databaseType)) {
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(root.get("databaseType").as(String.class)),
                        "%" + databaseType.toLowerCase() + "%"
                ));
            }

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    //  THÊM MỚI: Update connection with new DTO
    public DatabaseConnectionDto updateConnection(UUID id, UpdateDatabaseConnectionRequest request) {
        log.info("Updating database connection: {}", id);

        DatabaseConnection existing = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Connection not found with ID: " + id));

        // Check unique name if changed
        if (!existing.getConnectionName().equals(request.getConnectionName()) &&
                repository.existsByConnectionName(request.getConnectionName())) {
            throw new IllegalArgumentException("Connection name already exists: " + request.getConnectionName());
        }

        existing.setConnectionName(request.getConnectionName());
        existing.setDatabaseType(request.getDatabaseType());
        existing.setDriverClassName(getDriverClassName(request.getDatabaseType()));
        existing.setJdbcUrl(request.getJdbcUrl());
        existing.setUsername(request.getUsername());

        //  Only update password if provided
        if (request.getPassword() != null && !request.getPassword().trim().isEmpty()) {
            existing.setEncryptedPassword(passwordEncoder.encode(request.getPassword()));
        }

        existing.setMaxPoolSize(request.getMaxPoolSize() != null ? request.getMaxPoolSize() : existing.getMaxPoolSize());
        existing.setMinIdle(request.getMinIdle() != null ? request.getMinIdle() : existing.getMinIdle());
        existing.setConnectionTimeout(request.getConnectionTimeout() != null ? request.getConnectionTimeout() : existing.getConnectionTimeout());
        existing.setTestQuery(StringUtils.isNotBlank(request.getTestQuery()) ? request.getTestQuery() : getTestQuery(request.getDatabaseType()));
        existing.setDescription(request.getDescription());
        existing.setUpdatedAt(LocalDateTime.now());

        DatabaseConnection saved = repository.save(existing);
        log.info("Updated database connection with ID: {}", saved.getId());

        return mapper.toDto(saved);
    }

    //  THÊM MỚI: Search connections với keyword
    @Transactional(readOnly = true)
    public Page<DatabaseConnectionDto> searchConnections(String keyword, Pageable pageable) {
        log.debug("Searching connections with keyword: {}", keyword);

        Page<DatabaseConnection> entityPage = repository.findBySearchTerm(keyword, pageable);
        return entityPage.map(mapper::toDto);
    }

    //  THÊM MỚI: Statistics methods
    @Transactional(readOnly = true)
    public List<Object[]> getConnectionStatsByStatus() {
        return repository.getConnectionStatsByStatus();
    }

    @Transactional(readOnly = true)
    public List<Object[]> getConnectionStatsByType() {
        return repository.getConnectionStatsByType();
    }

    //  HELPER: Get driver class name based on database type
    private String getDriverClassName(DatabaseConnection.DatabaseType databaseType) {
        return switch (databaseType) {
            case MYSQL -> "com.mysql.cj.jdbc.Driver";
            case POSTGRESQL -> "org.postgresql.Driver";
            case ORACLE -> "oracle.jdbc.OracleDriver";
            case SQL_SERVER -> "com.microsoft.sqlserver.jdbc.SQLServerDriver";
            case H2 -> "org.h2.Driver";
            default -> "org.h2.Driver";
        };
    }

    //  HELPER: Get test query based on database type
    private String getTestQuery(DatabaseConnection.DatabaseType databaseType) {
        return switch (databaseType) {
            case MYSQL, POSTGRESQL, SQL_SERVER, H2 -> "SELECT 1";
            case ORACLE -> "SELECT 1 FROM DUAL";
            default -> "SELECT 1";
        };
    }

    /**
     * Test database connection without saving to database
     */
    public TestConnectionResponse testConnectionWithoutSave(TestConnectionRequest request) {
        log.info("Testing connection without save: {}", request.getConnectionName());

        long startTime = System.currentTimeMillis();

        try {
            // Create temporary HikariConfig for testing
            HikariConfig config = createTemporaryHikariConfig(request);

            // Test connection
            try (HikariDataSource dataSource = new HikariDataSource(config);
                 Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {

                // Use provided test query or default one
                String testQuery = StringUtils.isNotBlank(request.getTestQuery())
                        ? request.getTestQuery()
                        : request.getDatabaseType().getDefaultTestQuery();

                ResultSet rs = stmt.executeQuery(testQuery);

                long responseTime = System.currentTimeMillis() - startTime;

                return TestConnectionResponse.builder()
                        .success(true)
                        .message("Connection test successful (without saving)")
                        .responseTimeMs(responseTime)
                        .testedAt(LocalDateTime.now())
                        .metadata(Map.of(
                                "databaseType", request.getDatabaseType().toString(),
                                "host", request.getHost() != null ? request.getHost() : "embedded",
                                "port", request.getPort() != null ? request.getPort().toString() : "default",
                                "databaseName", request.getDatabaseName(),
                                "testMode", "WITHOUT_SAVE"
                        ))
                        .build();

            }

        } catch (Exception e) {
            long responseTime = System.currentTimeMillis() - startTime;

            log.error("Connection test failed: {}", e.getMessage());

            return TestConnectionResponse.builder()
                    .success(false)
                    .message("Connection test failed: " + e.getMessage())
                    .responseTimeMs(responseTime)
                    .testedAt(LocalDateTime.now())
                    .metadata(Map.of(
                            "error", e.getClass().getSimpleName(),
                            "testMode", "WITHOUT_SAVE"
                    ))
                    .build();
        }
    }

    /**
     * Create temporary HikariConfig for testing purposes
     */
    private HikariConfig createTemporaryHikariConfig(TestConnectionRequest request) {
        HikariConfig config = new HikariConfig();

        // Set basic connection properties
        String jdbcUrl = StringUtils.isNotBlank(request.getJdbcUrl())
                ? request.getJdbcUrl()
                : buildJdbcUrl(request);

        config.setJdbcUrl(jdbcUrl);
        config.setUsername(request.getUsername());
        config.setPassword(request.getPassword());

        // Set driver class
        String driverClass = StringUtils.isNotBlank(request.getDriverClassName())
                ? request.getDriverClassName()
                : request.getDatabaseType().getDefaultDriverClass();
        config.setDriverClassName(driverClass);

        // Set pool configuration for testing (smaller pool)
        config.setMaximumPoolSize(Math.min(request.getMaxPoolSize(), 2)); // Max 2 for testing
        config.setMinimumIdle(1); // Min 1 for testing
        config.setConnectionTimeout(request.getConnectionTimeout());
        config.setValidationTimeout(5000); // 5 seconds for validation
        config.setIdleTimeout(10000); // 10 seconds idle timeout for testing
        config.setMaxLifetime(30000); // 30 seconds max lifetime for testing

        // Set connection test query
        String testQuery = StringUtils.isNotBlank(request.getTestQuery())
                ? request.getTestQuery()
                : request.getDatabaseType().getDefaultTestQuery();
        config.setConnectionTestQuery(testQuery);

        // Pool name for identification
        config.setPoolName("TestPool-" + request.getConnectionName() + "-" + System.currentTimeMillis());

        return config;
    }

    /**
     * Build JDBC URL from request parameters
     */
    private String buildJdbcUrl(TestConnectionRequest request) {
        DatabaseConnection.DatabaseType dbType = request.getDatabaseType();

        switch (dbType) {
            case MYSQL:
                return String.format("jdbc:mysql://%s:%d/%s?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true",
                        request.getHost(), request.getPort(), request.getDatabaseName());

            case POSTGRESQL:
                return String.format("jdbc:postgresql://%s:%d/%s",
                        request.getHost(), request.getPort(), request.getDatabaseName());

            case ORACLE:
                return String.format("jdbc:oracle:thin:@%s:%d:%s",
                        request.getHost(), request.getPort(), request.getDatabaseName());

            case SQL_SERVER:
                return String.format("jdbc:sqlserver://%s:%d;databaseName=%s",
                        request.getHost(), request.getPort(), request.getDatabaseName());

            case H2:
                // H2 có thể là file-based hoặc in-memory
                if (request.getDatabaseName().startsWith("mem:") || request.getDatabaseName().contains(":mem:")) {
                    return "jdbc:h2:" + request.getDatabaseName();
                } else {
                    return "jdbc:h2:file:./" + request.getDatabaseName();
                }

            default:
                throw new IllegalArgumentException("Unsupported database type: " + dbType);
        }
    }
}