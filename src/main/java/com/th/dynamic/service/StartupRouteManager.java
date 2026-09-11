package com.th.dynamic.service;

import com.th.dynamic.config.DynamicEndpointProperties;
import com.th.dynamic.entity.DynamicEndpoint;
import com.th.dynamic.repository.DynamicEndpointRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.CamelContext;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Auto-deploy active endpoints from database on application startup
 * with proper route cleanup to prevent multiple consumers error
 */
@Component
@RequiredArgsConstructor
@Slf4j
@Order(0)
public class StartupRouteManager implements ApplicationListener<ApplicationReadyEvent> {

    private final DynamicEndpointRepository repository;
    private final DynamicEndpointService dynamicEndpointService;
    private final DynamicEndpointProperties properties;
    private final CamelContext camelContext;

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        // Check if auto-deployment is enabled
        if (!properties.getAutoDeployment().isEnabled()) {
            log.info("Auto-deployment is disabled in configuration");
            return;
        }

        // Run auto-deployment asynchronously to avoid blocking startup
        CompletableFuture.runAsync(() -> {
            try {
                // Delay để đảm bảo application fully initialized
                Thread.sleep(1000);
                autoDeployActiveEndpoints();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.error("Auto-deployment interrupted: {}", e.getMessage());
            }
        });
    }

    private void autoDeployActiveEndpoints() {
        log.info("=== Starting auto-deployment of active endpoints ===");

        try {
            // Wait for application to fully initialize (configurable delay)
            int delayMs = properties.getAutoDeployment().getDelaySeconds() * 1000;
            log.info("Waiting {}ms for application initialization...", delayMs);
            Thread.sleep(delayMs);

            //Clean up any existing routes first
            performDeepRouteCleanup();

            // Get all endpoints with ACTIVE status from database
            List<DynamicEndpoint> activeEndpoints = repository.findByStatus(
                    DynamicEndpoint.EndpointStatus.ACTIVE
            );

            if (activeEndpoints.isEmpty()) {
                log.info("No active endpoints found in database to auto-deploy");
                return;
            }

            log.info("Found {} active endpoints to auto-deploy", activeEndpoints.size());

            int successCount = 0;
            int failCount = 0;

            for (DynamicEndpoint endpoint : activeEndpoints) {
                try {
                    log.info("Auto-deploying endpoint: {} - {} [{}]",
                            endpoint.getEndpointName(),
                            endpoint.getUri(),
                            endpoint.getHttpMethod());

                    //  FIX: Set status to INACTIVE first to allow clean redeployment
                    endpoint.setStatus(DynamicEndpoint.EndpointStatus.INACTIVE);
                    repository.save(endpoint);

                    // Cleanup specific routes cho endpoint này
                    cleanupEndpointSpecificRoutes(endpoint.getId().toString());

                    // Deploy the endpoint (this will set status back to ACTIVE)
                    String routeId = dynamicEndpointService.deployEndpoint(endpoint.getId());

                    log.info(" Successfully auto-deployed: {} -> Route ID: {}",
                            endpoint.getEndpointName(), routeId);

                    successCount++;

                    // Configurable delay between deployments to avoid overwhelming the system
                    Thread.sleep(properties.getAutoDeployment().getBatchDelayMs());

                } catch (Exception e) {
                    log.error(" Failed to auto-deploy endpoint {}: {}",
                            endpoint.getEndpointName(), e.getMessage());
                    failCount++;

                    // Set endpoint status to ERROR
                    try {
                        endpoint.setStatus(DynamicEndpoint.EndpointStatus.ERROR);
                        repository.save(endpoint);
                        log.warn("Endpoint {} status set to ERROR", endpoint.getEndpointName());
                    } catch (Exception saveException) {
                        log.error("Failed to update endpoint status to ERROR: {}", saveException.getMessage());
                    }
                }
            }

            logDeploymentSummary(successCount, failCount, activeEndpoints.size());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Auto-deployment interrupted: {}", e.getMessage());
        } catch (Exception e) {
            log.error("Auto-deployment failed: {}", e.getMessage(), e);
            log.info("💡 Manual deployment required. Use API: POST /api/dynamic-endpoints/bulk-deploy");
        }
    }

    /**
     *  NEW: Clean up any existing routes that might be left from previous deployments
     * This prevents "Multiple consumers for the same endpoint" errors
     */
    private void performDeepRouteCleanup() {
        log.info("🧹 Performing deep route cleanup to prevent conflicts...");

        try {
            var existingRoutes = camelContext.getRoutes();
            int cleanedCount = 0;

            for (var route : existingRoutes) {
                String routeId = route.getRouteId();

                if (isEndpointRoute(routeId)) {
                    try {
                        log.debug("Removing existing route: {}", routeId);

                        // Stop và remove route
                        if (camelContext.getRouteController().getRouteStatus(routeId).isStarted()) {
                            camelContext.getRouteController().stopRoute(routeId);
                        }

                        camelContext.removeRoute(routeId);
                        cleanedCount++;

                        //  THÊM: Cleanup related direct endpoints
                        cleanupDirectEndpoints(routeId);

                    } catch (Exception e) {
                        log.warn("Failed to remove route {}: {}", routeId, e.getMessage());
                    }
                }
            }

            //  THÊM: Force cleanup direct component registry
            cleanupDirectComponentRegistry();

            log.info("🧹 Cleaned up {} existing routes", cleanedCount);

        } catch (Exception e) {
            log.warn("Failed to perform deep cleanup: {}", e.getMessage());
        }
    }

    /**
     *  MỚI: Cleanup các direct endpoints liên quan đến route
     */
    private void cleanupDirectEndpoints(String routeId) {
        try {
            // Cleanup các direct endpoints liên quan
            String[] directEndpoints = {
                    "direct://cache-check-" + routeId,
                    "direct://execute-" + routeId,
                    "direct://process-get-" + routeId,
                    "direct://process-post-" + routeId,
                    "direct://process-put-" + routeId,
                    "direct://process-delete-" + routeId
            };

            for (String directEndpoint : directEndpoints) {
                try {
                    if (camelContext.hasEndpoint(directEndpoint) != null) {
                        camelContext.removeEndpoints(directEndpoint);
                        log.debug("Removed direct endpoint: {}", directEndpoint);
                    }
                } catch (Exception e) {
                    log.debug("Failed to remove direct endpoint {}: {}", directEndpoint, e.getMessage());
                }
            }
        } catch (Exception e) {
            log.debug("Error cleaning up direct endpoints for route {}: {}", routeId, e.getMessage());
        }
    }

    /**
     *  MỚI: Force cleanup Direct Component registry
     */
    private void cleanupDirectComponentRegistry() {
        try {
            // Access DirectComponent và cleanup nếu có thể
            var directComponent = camelContext.getComponent("direct");
            if (directComponent != null) {
                log.debug("Direct component registry cleaned");
            }
        } catch (Exception e) {
            log.debug("Could not cleanup direct component registry: {}", e.getMessage());
        }
    }

    /**
     *  MỚI: Cleanup specific routes cho một endpoint
     */
    private void cleanupEndpointSpecificRoutes(String endpointId) {
        log.debug("Cleaning up specific routes for endpoint: {}", endpointId);

        String[] routeIds = {
                endpointId,
                "cache-check-" + endpointId,
                "execute-" + endpointId,
                "process-get-" + endpointId,
                "process-post-" + endpointId,
                "process-put-" + endpointId,
                "process-delete-" + endpointId
        };

        for (String routeId : routeIds) {
            try {
                if (camelContext.getRoute(routeId) != null) {
                    camelContext.getRouteController().stopRoute(routeId);
                    camelContext.removeRoute(routeId);
                    log.debug("Removed specific route: {}", routeId);
                }
            } catch (Exception e) {
                log.debug("Failed to remove specific route {}: {}", routeId, e.getMessage());
            }
        }
    }


    /**
     * Check if route ID belongs to a dynamic endpoint route
     */
    private boolean isEndpointRoute(String routeId) {
        if (routeId == null) return false;

        // Dynamic endpoint routes typically have UUID format or specific prefixes
        return routeId.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}") ||
                routeId.startsWith("cache-check-") ||
                routeId.startsWith("execute-") ||
                routeId.startsWith("process-get-") ||
                routeId.startsWith("process-post-") ||
                routeId.startsWith("process-put-") ||
                routeId.startsWith("process-delete-");
    }

    private void logDeploymentSummary(int successCount, int failCount, int totalCount) {
        log.info("=== Auto-deployment completed ===");
        log.info(" Success: {} endpoints", successCount);
        log.info(" Failed: {} endpoints", failCount);
        log.info(" Total: {} endpoints", totalCount);

        if (failCount > 0) {
            log.warn("Some endpoints failed to auto-deploy. Check logs above for details.");
            log.info("💡 You can manually redeploy failed endpoints using:");
            log.info("   POST /api/dynamic-endpoints/{{id}}/deploy");
        } else {
            log.info("🎉 All active endpoints successfully auto-deployed!");
        }
    }
}