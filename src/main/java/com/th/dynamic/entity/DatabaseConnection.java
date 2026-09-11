package com.th.dynamic.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "database_connections")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DatabaseConnection {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 100)
    private String connectionName;

    @Column(nullable = false, length = 255)
    private String driverClassName;

    @Column(nullable = false, length = 500)
    private String jdbcUrl;

    @Column(nullable = false, length = 100)
    private String username;

    @Column(nullable = true, length = 255)
    private String encryptedPassword;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private DatabaseType databaseType;

    @Column(name = "max_pool_size")
    private Integer maxPoolSize = 10;

    @Column(name = "min_idle")
    private Integer minIdle = 2;

    @Column(name = "connection_timeout")
    private Long connectionTimeout = 30000L;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ConnectionStatus status = ConnectionStatus.INACTIVE;

    @Column(name = "test_query", length = 255)
    private String testQuery;

    @Column(columnDefinition = "TEXT")
    private String description;

    @CreationTimestamp
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @Column(name = "last_tested_at")
    private LocalDateTime lastTestedAt;

    @Column(name = "last_test_result", columnDefinition = "TEXT")
    private String lastTestResult;

    public enum DatabaseType {
        POSTGRESQL("org.postgresql.Driver", "SELECT 1"),
        MYSQL("com.mysql.cj.jdbc.Driver", "SELECT 1"),
        ORACLE("oracle.jdbc.OracleDriver", "SELECT 1 FROM DUAL"),
        SQL_SERVER("com.microsoft.sqlserver.jdbc.SQLServerDriver", "SELECT 1"),
        H2("org.h2.Driver", "SELECT 1");

        private final String defaultDriverClass;
        private final String defaultTestQuery;

        DatabaseType(String defaultDriverClass, String defaultTestQuery) {
            this.defaultDriverClass = defaultDriverClass;
            this.defaultTestQuery = defaultTestQuery;
        }

        public String getDefaultDriverClass() { return defaultDriverClass; }
        public String getDefaultTestQuery() { return defaultTestQuery; }
    }

    public enum ConnectionStatus {
        ACTIVE, INACTIVE, ERROR, TESTING
    }
}