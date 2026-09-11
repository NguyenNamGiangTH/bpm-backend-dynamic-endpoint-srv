package com.th.dynamic.repository;

import com.th.dynamic.entity.DatabaseConnection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;  //  
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DatabaseConnectionRepository extends
        JpaRepository<DatabaseConnection, UUID>,
        JpaSpecificationExecutor<DatabaseConnection> {

    Optional<DatabaseConnection> findByConnectionName(String connectionName);

    List<DatabaseConnection> findByStatus(DatabaseConnection.ConnectionStatus status);

    List<DatabaseConnection> findByDatabaseType(DatabaseConnection.DatabaseType databaseType);

    @Query("SELECT dc FROM DatabaseConnection dc WHERE dc.status = 'ACTIVE'")
    List<DatabaseConnection> findAllActive();

    boolean existsByConnectionName(String connectionName);

    @Query("SELECT COUNT(dc) FROM DatabaseConnection dc WHERE dc.status = 'ACTIVE'")
    long countActiveConnections();

    //   Pagination support methods với manual filtering
    @Query("SELECT dc FROM DatabaseConnection dc WHERE " +
            "(:connectionName IS NULL OR LOWER(dc.connectionName) LIKE LOWER(CONCAT('%', :connectionName, '%'))) AND " +
            "(:status IS NULL OR dc.status = :status) AND " +
            "(:databaseType IS NULL OR LOWER(dc.databaseType) LIKE LOWER(CONCAT('%', :databaseType, '%')))")
    Page<DatabaseConnection> findWithFilters(
            @Param("connectionName") String connectionName,
            @Param("status") DatabaseConnection.ConnectionStatus status,
            @Param("databaseType") String databaseType,
            Pageable pageable);

    //   Search methods
    @Query("SELECT dc FROM DatabaseConnection dc WHERE " +
            "LOWER(dc.connectionName) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
            "LOWER(dc.description) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
            "LOWER(dc.jdbcUrl) LIKE LOWER(CONCAT('%', :search, '%'))")
    Page<DatabaseConnection> findBySearchTerm(@Param("search") String search, Pageable pageable);

    //   Combined search với filters
    @Query("SELECT dc FROM DatabaseConnection dc WHERE " +
            "(:search IS NULL OR " +
            " LOWER(dc.connectionName) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
            " LOWER(dc.description) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
            " LOWER(dc.jdbcUrl) LIKE LOWER(CONCAT('%', :search, '%'))" +
            ") AND " +
            "(:status IS NULL OR dc.status = :status) AND " +
            "(:databaseType IS NULL OR LOWER(dc.databaseType) LIKE LOWER(CONCAT('%', :databaseType, '%')))")
    Page<DatabaseConnection> findWithSearchAndFilters(
            @Param("search") String search,
            @Param("status") DatabaseConnection.ConnectionStatus status,
            @Param("databaseType") String databaseType,
            Pageable pageable);

    //   Pagination versions của existing methods
    Page<DatabaseConnection> findByConnectionNameContainingIgnoreCase(String connectionName, Pageable pageable);
    Page<DatabaseConnection> findByStatus(DatabaseConnection.ConnectionStatus status, Pageable pageable);
    Page<DatabaseConnection> findByDatabaseTypeContainingIgnoreCase(String databaseType, Pageable pageable);

    //   Statistics methods
    @Query("SELECT dc.status, COUNT(dc) FROM DatabaseConnection dc GROUP BY dc.status")
    List<Object[]> getConnectionStatsByStatus();

    @Query("SELECT dc.databaseType, COUNT(dc) FROM DatabaseConnection dc GROUP BY dc.databaseType")
    List<Object[]> getConnectionStatsByType();

    //   Health check methods
    @Query("SELECT dc FROM DatabaseConnection dc WHERE " +
            "dc.lastTestedAt IS NULL OR dc.lastTestedAt < :since")
    List<DatabaseConnection> findConnectionsNotTestedSince(@Param("since") java.time.LocalDateTime since);

    @Query("SELECT dc FROM DatabaseConnection dc WHERE dc.status = 'ACTIVE' AND " +
            "(dc.lastTestedAt IS NULL OR dc.lastTestResult = 'FAILED')")
    List<DatabaseConnection> findActiveConnectionsNeedingHealthCheck();
}