package com.th.dynamic.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Cache service for managing endpoint response caching
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CacheService {

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;

    /**
     * Check if a cache key exists
     */
    public boolean isCached(String cacheKey) {
        try {
            Boolean exists = redisTemplate.hasKey(cacheKey);
            return Boolean.TRUE.equals(exists);
        } catch (Exception e) {
            log.warn("Failed to check cache key {}: {}", cacheKey, e.getMessage());
            return false;
        }
    }

    /**
     * Get value from cache
     */
    public Object getFromCache(String cacheKey) {
        try {
            Object cachedValue = redisTemplate.opsForValue().get(cacheKey);
            if (cachedValue != null) {
                log.debug("Cache hit for key: {}", cacheKey);
                return cachedValue;
            }
            log.debug("Cache miss for key: {}", cacheKey);
            return null;
        } catch (Exception e) {
            log.warn("Failed to get from cache key {}: {}", cacheKey, e.getMessage());
            return null;
        }
    }

    /**
     * Store value in cache with TTL
     */
    public void setToCache(String cacheKey, Object value, int ttlSeconds) {
        try {
            redisTemplate.opsForValue().set(cacheKey, value, Duration.ofSeconds(ttlSeconds));
            log.debug("Cached value for key: {} with TTL: {}s", cacheKey, ttlSeconds);
        } catch (Exception e) {
            log.warn("Failed to set cache key {}: {}", cacheKey, e.getMessage());
        }
    }

    /**
     * Store value in cache with default TTL (5 minutes)
     */
    public void setToCache(String cacheKey, Object value) {
        setToCache(cacheKey, value, 300); // 5 minutes default
    }

    /**
     * Remove value from cache
     */
    public void removeFromCache(String cacheKey) {
        try {
            redisTemplate.delete(cacheKey);
            log.debug("Removed cache key: {}", cacheKey);
        } catch (Exception e) {
            log.warn("Failed to remove cache key {}: {}", cacheKey, e.getMessage());
        }
    }

    /**
     * Clear all cache entries matching pattern
     */
    public void clearCachePattern(String pattern) {
        try {
            var keys = redisTemplate.keys(pattern);
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
                log.info("Cleared {} cache entries matching pattern: {}", keys.size(), pattern);
            }
        } catch (Exception e) {
            log.warn("Failed to clear cache pattern {}: {}", pattern, e.getMessage());
        }
    }

    /**
     * Get cache TTL
     */
    public Long getCacheTtl(String cacheKey) {
        try {
            return redisTemplate.getExpire(cacheKey, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("Failed to get TTL for cache key {}: {}", cacheKey, e.getMessage());
            return null;
        }
    }

    /**
     * Extend cache TTL
     */
    public void extendCacheTtl(String cacheKey, int additionalTtlSeconds) {
        try {
            Long currentTtl = getCacheTtl(cacheKey);
            if (currentTtl != null && currentTtl > 0) {
                redisTemplate.expire(cacheKey, Duration.ofSeconds(currentTtl + additionalTtlSeconds));
                log.debug("Extended TTL for cache key: {} by {}s", cacheKey, additionalTtlSeconds);
            }
        } catch (Exception e) {
            log.warn("Failed to extend TTL for cache key {}: {}", cacheKey, e.getMessage());
        }
    }

    /**
     * Get cache statistics
     */
    public CacheStatistics getCacheStatistics() {
        try {
            var connection = redisTemplate.getConnectionFactory().getConnection();
            var info = connection.info();

            return CacheStatistics.builder()
                    .totalKeys(connection.dbSize())
                    .usedMemory(extractMemoryUsage(info))
                    .connectedClients(extractConnectedClients(info))
                    .cacheHits(extractCacheHits(info))
                    .cacheMisses(extractCacheMisses(info))
                    .build();
        } catch (Exception e) {
            log.warn("Failed to get cache statistics: {}", e.getMessage());
            return CacheStatistics.builder().build();
        }
    }

    /**
     * Build cache key for endpoint
     */
    public String buildEndpointCacheKey(String endpointId, String queryString, String requestBody) {
        StringBuilder keyBuilder = new StringBuilder("endpoint:")
                .append(endpointId);

        if (queryString != null && !queryString.isEmpty()) {
            keyBuilder.append(":query:").append(queryString.hashCode());
        }

        if (requestBody != null && !requestBody.isEmpty()) {
            keyBuilder.append(":body:").append(requestBody.hashCode());
        }

        return keyBuilder.toString();
    }

    /**
     * Build cache key for database connection
     */
    public String buildConnectionCacheKey(String connectionId) {
        return "connection:" + connectionId;
    }

    /**
     * Build cache key for endpoint metadata
     */
    public String buildEndpointMetaCacheKey(String endpointId) {
        return "endpoint:meta:" + endpointId;
    }

    // Private helper methods
    private String extractMemoryUsage(java.util.Properties info) {
        try {
            return info.getProperty("used_memory_human", "Unknown");
        } catch (Exception e) {
            return "Unknown";
        }
    }

    private Integer extractConnectedClients(java.util.Properties info) {
        try {
            return Integer.parseInt(info.getProperty("connected_clients", "0"));
        } catch (Exception e) {
            return 0;
        }
    }

    private Long extractCacheHits(java.util.Properties info) {
        try {
            return Long.parseLong(info.getProperty("keyspace_hits", "0"));
        } catch (Exception e) {
            return 0L;
        }
    }

    private Long extractCacheMisses(java.util.Properties info) {
        try {
            return Long.parseLong(info.getProperty("keyspace_misses", "0"));
        } catch (Exception e) {
            return 0L;
        }
    }

    // Cache Statistics DTO
    @lombok.Data
    @lombok.Builder
    public static class CacheStatistics {
        private Long totalKeys;
        private String usedMemory;
        private Integer connectedClients;
        private Long cacheHits;
        private Long cacheMisses;
        private Double hitRate;

        public Double getHitRate() {
            if (cacheHits != null && cacheMisses != null && (cacheHits + cacheMisses) > 0) {
                return (double) cacheHits / (cacheHits + cacheMisses) * 100;
            }
            return 0.0;
        }
    }
}