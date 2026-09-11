package com.th.dynamic.repository;

import com.th.dynamic.entity.DynamicEndpoint;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DynamicEndpointRepository extends JpaRepository<DynamicEndpoint, UUID> {

    Optional<DynamicEndpoint> findByEndpointName(String endpointName);

    List<DynamicEndpoint> findByStatus(DynamicEndpoint.EndpointStatus status);

    Page<DynamicEndpoint> findByStatus(DynamicEndpoint.EndpointStatus status, Pageable pageable);

    List<DynamicEndpoint> findByHttpMethod(DynamicEndpoint.HttpMethod httpMethod);

    Page<DynamicEndpoint> findByHttpMethod(DynamicEndpoint.HttpMethod httpMethod, Pageable pageable);

    Page<DynamicEndpoint> findByStatusAndHttpMethod(
            DynamicEndpoint.EndpointStatus status,
            DynamicEndpoint.HttpMethod httpMethod,
            Pageable pageable
    );

    boolean existsByUriAndHttpMethod(String uri, DynamicEndpoint.HttpMethod httpMethod);

    @Query("SELECT de FROM DynamicEndpoint de WHERE de.status = 'ACTIVE'")
    List<DynamicEndpoint> findAllActive();

    @Query("SELECT de FROM DynamicEndpoint de WHERE de.databaseConnectionId = :connectionId")
    List<DynamicEndpoint> findByDatabaseConnectionId(@Param("connectionId") UUID connectionId);

    @Query("SELECT de FROM DynamicEndpoint de WHERE de.uri LIKE :pattern")
    List<DynamicEndpoint> findByUriPattern(@Param("pattern") String pattern);

    @Query("SELECT COUNT(de) FROM DynamicEndpoint de WHERE de.status = 'ACTIVE'")
    long countActiveEndpoints();

    @Query("SELECT de FROM DynamicEndpoint de WHERE de.status = :status AND de.databaseConnectionId = :connectionId")
    List<DynamicEndpoint> findByStatusAndDatabaseConnectionId(
            @Param("status") DynamicEndpoint.EndpointStatus status,
            @Param("connectionId") UUID connectionId
    );

    @Query("SELECT de FROM DynamicEndpoint de WHERE de.endpointName LIKE %:name%")
    List<DynamicEndpoint> findByEndpointNameContaining(@Param("name") String name);

    @Query("SELECT de FROM DynamicEndpoint de WHERE de.isLatest = true")
    List<DynamicEndpoint> findAllLatestVersions();

    @Query("SELECT de FROM DynamicEndpoint de WHERE de.createdBy = :createdBy")
    List<DynamicEndpoint> findByCreatedBy(@Param("createdBy") String createdBy);

    @Query("SELECT de FROM DynamicEndpoint de WHERE de.cacheEnabled = true AND de.status = 'ACTIVE'")
    List<DynamicEndpoint> findAllCachedActiveEndpoints();

    @Query("SELECT de FROM DynamicEndpoint de WHERE de.rateLimitEnabled = true AND de.status = 'ACTIVE'")
    List<DynamicEndpoint> findAllRateLimitedActiveEndpoints();

    @Query("SELECT DISTINCT de.databaseConnectionId FROM DynamicEndpoint de WHERE de.databaseConnectionId IS NOT NULL")
    List<UUID> findAllUsedDatabaseConnectionIds();

    // Additional methods needed for the service
    @Query("SELECT de FROM DynamicEndpoint de WHERE de.uri = :uri AND de.httpMethod = :httpMethod")
    Optional<DynamicEndpoint> findByUriAndHttpMethod(@Param("uri") String uri, @Param("httpMethod") DynamicEndpoint.HttpMethod httpMethod);

    @Query("SELECT COUNT(de) FROM DynamicEndpoint de WHERE de.status = :status")
    long countByStatus(@Param("status") DynamicEndpoint.EndpointStatus status);

    @Query("SELECT de FROM DynamicEndpoint de WHERE de.status IN (:statuses)")
    List<DynamicEndpoint> findByStatusIn(@Param("statuses") List<DynamicEndpoint.EndpointStatus> statuses);

    @Query("SELECT de FROM DynamicEndpoint de WHERE de.createdAt >= :fromDate")
    List<DynamicEndpoint> findRecentEndpoints(@Param("fromDate") java.time.LocalDateTime fromDate);

    @Query("SELECT de.httpMethod, COUNT(de) FROM DynamicEndpoint de WHERE de.status = 'ACTIVE' GROUP BY de.httpMethod")
    List<Object[]> getActiveEndpointStatsByMethod();

    @Query("SELECT de.databaseConnectionId, COUNT(de) FROM DynamicEndpoint de WHERE de.databaseConnectionId IS NOT NULL GROUP BY de.databaseConnectionId")
    List<Object[]> getEndpointCountByDatabase();

    @Query("SELECT d FROM DynamicEndpoint d WHERE d.endpointName LIKE %:name% OR d.uri LIKE %:uri%")
    Page<DynamicEndpoint> findByEndpointNameContainingOrUriContaining(
            @Param("name") String name, @Param("uri") String uri, Pageable pageable);

    //  THÊM: Tìm endpoints với null route definition
    @Query("SELECT d FROM DynamicEndpoint d WHERE d.routeDefinition IS NULL")
    List<DynamicEndpoint> findByRouteDefinitionIsNull();

    //  THÊM: Tìm endpoints với empty route definition
    @Query("SELECT d FROM DynamicEndpoint d WHERE d.routeDefinition IS NULL OR TRIM(d.routeDefinition) = ''")
    List<DynamicEndpoint> findByRouteDefinitionIsNullOrEmpty();

    //  THÊM: Count endpoints với null route definition
    @Query("SELECT COUNT(d) FROM DynamicEndpoint d WHERE d.routeDefinition IS NULL")
    long countByRouteDefinitionIsNull();

    //  THÊM: Tìm active endpoints với null route definition
    @Query("SELECT d FROM DynamicEndpoint d WHERE d.routeDefinition IS NULL AND d.status = :status")
    List<DynamicEndpoint> findByRouteDefinitionIsNullAndStatus(@Param("status") DynamicEndpoint.EndpointStatus status);
}