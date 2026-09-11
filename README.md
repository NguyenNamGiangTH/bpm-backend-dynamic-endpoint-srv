# Dynamic Endpoint Service - Architecture Overview

## 🎯 Architecture Summary

Dynamic Endpoint Service là một hệ thống **Enterprise-grade** cho phép tạo và quản lý **REST API endpoints động** mà không cần restart application. Hệ thống sử dụng **Apache Camel** để tạo routes động và **event-driven architecture** với Kafka + Redis để đồng bộ hóa trong môi trường **multi-node cluster**.

## 🏗️ System Architecture Diagram

```
┌─────────────────────────────────────────────────────────────────────────────────┐
│                              CLIENT LAYER                                      │
├─────────────────────────────────────────────────────────────────────────────────┤
│  ReactJS Frontend  │  Postman/API Tools  │  Other Microservices              │
└─────────────────────────────────────────────────────────────────────────────────┘
                                    │ HTTP REST API
┌─────────────────────────────────────────────────────────────────────────────────┐
│                           APPLICATION LAYER                                    │
├─────────────────────────────────────────────────────────────────────────────────┤
│                                                                                 │
│  ┌─────────────────────┐  ┌─────────────────────┐  ┌─────────────────────┐     │
│  │      NODE-1         │  │      NODE-2         │  │      NODE-N         │     │
│  │  (Dynamic Endpoint  │  │  (Dynamic Endpoint  │  │  (Dynamic Endpoint  │     │
│  │     Service)        │  │     Service)        │  │     Service)        │     │
│  │                     │  │                     │  │                     │     │
│  │ ┌─────────────────┐ │  │ ┌─────────────────┐ │  │ ┌─────────────────┐ │     │
│  │ │REST Controllers │ │  │ │REST Controllers │ │  │ │REST Controllers │ │     │
│  │ │- DB Connection  │ │  │ │- DB Connection  │ │  │ │- DB Connection  │ │     │
│  │ │- Dynamic Endpoint│ │  │ │- Dynamic Endpoint│ │  │ │- Dynamic Endpoint│ │     │
│  │ └─────────────────┘ │  │ └─────────────────┘ │  │ └─────────────────┘ │     │
│  │ ┌─────────────────┐ │  │ ┌─────────────────┐ │  │ ┌─────────────────┐ │     │
│  │ │  Apache Camel   │ │  │ │  Apache Camel   │ │  │ │  Apache Camel   │ │     │
│  │ │- Route Builder  │ │  │ │- Route Builder  │ │  │ │- Route Builder  │ │     │
│  │ │- Dynamic Routes │ │  │ │- Dynamic Routes │ │  │ │- Dynamic Routes │ │     │
│  │ │- HTTP Endpoints │ │  │ │- HTTP Endpoints │ │  │ │- HTTP Endpoints │ │     │
│  │ └─────────────────┘ │  │ └─────────────────┘ │  │ └─────────────────┘ │     │
│  │ ┌─────────────────┐ │  │ ┌─────────────────┐ │  │ ┌─────────────────┐ │     │
│  │ │Route Managers   │ │  │ │Route Managers   │ │  │ │Route Managers   │ │     │
│  │ │- Startup        │ │  │ │- Startup        │ │  │ │- Startup        │ │     │
│  │ │- Distributed    │ │  │ │- Distributed    │ │  │ │- Distributed    │ │     │
│  │ └─────────────────┘ │  │ └─────────────────┘ │  │ └─────────────────┘ │     │
│  └─────────────────────┘  └─────────────────────┘  └─────────────────────┘     │
│                                    │                                           │
│                    ┌───────────────┼───────────────┐                          │
│                    │               │               │                          │
└────────────────────┼───────────────┼───────────────┼──────────────────────────┘
                     │               │               │
┌─────────────────────────────────────────────────────────────────────────────────┐
│                         COORDINATION LAYER                                     │
├─────────────────────────────────────────────────────────────────────────────────┤
│                                                                                 │
│  ┌─────────────────────┐           ┌─────────────────────┐                     │
│  │     Apache Kafka    │           │    Redis Cluster    │                     │
│  │                     │           │                     │                     │
│  │ ┌─────────────────┐ │           │ ┌─────────────────┐ │                     │
│  │ │Topic:           │ │           │ │Hash Key:        │ │                     │
│  │ │"route-events"   │ │           │ │"active-routes"  │ │                     │
│  │ │                 │ │           │ │                 │ │                     │
│  │ │Events:          │ │           │ │Route Definitions│ │                     │
│  │ │- DEPLOY         │ │◄─────────►│ │JSON Serialized  │ │                     │
│  │ │- UNDEPLOY       │ │           │ │Cross-Node Sync  │ │                     │
│  │ │- UPDATE         │ │           │ │Persistent Store │ │                     │
│  │ └─────────────────┘ │           │ └─────────────────┘ │                     │
│  └─────────────────────┘           └─────────────────────┘                     │
│                                                                                 │
└─────────────────────────────────────────────────────────────────────────────────┘
                                    │
┌─────────────────────────────────────────────────────────────────────────────────┐
│                           PERSISTENCE LAYER                                    │
├─────────────────────────────────────────────────────────────────────────────────┤
│                                                                                 │
│  ┌─────────────────────┐           ┌─────────────────────┐                     │
│  │   PostgreSQL DB     │           │  Target Databases   │                     │
│  │                     │           │                     │                     │
│  │ Tables:             │           │ ┌─────────────────┐ │                     │
│  │ - database_         │           │ │ PostgreSQL      │ │                     │
│  │   connections       │           │ │ MySQL           │ │                     │
│  │ - dynamic_endpoints │◄─────────►│ │ Oracle          │ │                     │
│  │ - audit_logs        │           │ │ SQL Server      │ │                     │
│  │                     │           │ │ MongoDB         │ │                     │
│  │ Connection Pool:    │           │ └─────────────────┘ │                     │
│  │ HikariCP            │           │                     │                     │
│  └─────────────────────┘           └─────────────────────┘                     │
│                                                                                 │
└─────────────────────────────────────────────────────────────────────────────────┘
```

## 🔄 Component Responsibilities

### 1. **REST API Controllers**
```
┌─────────────────────────────────────────────────────────────┐
│              REST API ENDPOINTS                             │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│  DatabaseConnectionController                               │
│  ├── POST   /api/database-connections                       │
│  ├── GET    /api/database-connections/{id}                  │
│  ├── PUT    /api/database-connections/{id}                  │
│  ├── DELETE /api/database-connections/{id}                  │
│  ├── POST   /api/database-connections/{id}/test             │
│  └── GET    /api/database-connections/active                │
│                                                             │
│  DynamicEndpointController                                  │
│  ├── POST   /api/dynamic-endpoints                          │
│  ├── GET    /api/dynamic-endpoints/{id}                     │
│  ├── PUT    /api/dynamic-endpoints/{id}                     │
│  ├── DELETE /api/dynamic-endpoints/{id}                     │
│  ├── POST   /api/dynamic-endpoints/{id}/deploy              │
│  ├── POST   /api/dynamic-endpoints/{id}/undeploy            │
│  ├── POST   /api/dynamic-endpoints/{id}/test                │
│  ├── GET    /api/dynamic-endpoints/{id}/status              │
│  ├── POST   /api/dynamic-endpoints/bulk-deploy              │
│  └── POST   /api/dynamic-endpoints/validate                 │
│                                                             │
└─────────────────────────────────────────────────────────────┘

🎯 Role: Entry point cho client requests, validate input, 
         coordinate với business services
```

### 2. **Apache Kafka - Event Bus**
```
┌─────────────────────────────────────────────────────────────┐
│                    KAFKA TOPICS                            │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│  Topic: "route-events"                                      │
│  ├── Producer: Mỗi node khi deploy/undeploy endpoint        │
│  ├── Consumer: Tất cả nodes trong cluster                   │
│  └── Message Format:                                        │
│      {                                                      │
│        "routeId": "uuid",                                   │
│        "action": "DEPLOY|UNDEPLOY|UPDATE",                  │
│        "routeDefinition": "json",                           │
│        "nodeId": "node-identifier",                         │
│        "timestamp": "iso-datetime",                         │
│        "endpointName": "string",                            │
│        "uri": "/api/path",                                  │
│        "httpMethod": "GET|POST|PUT|DELETE"                  │
│      }                                                      │
│                                                             │
└─────────────────────────────────────────────────────────────┘

🎯 Role: 
- Broadcast route lifecycle events across cluster
- Ensure eventual consistency between nodes  
- Decouple route deployment từ API calls
- Enable horizontal scaling
```

### 3. **Redis - Distributed Cache**
```
┌─────────────────────────────────────────────────────────────┐
│                    REDIS STORAGE                           │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│  Hash: "active-routes"                                      │
│  ├── Key Pattern: route-uuid                                │
│  ├── Value: RouteDefinitionMessage (JSON)                   │
│  └── TTL: Persistent (no expiration)                        │
│                                                             │
│  Hash: "endpoint-cache"                                     │
│  ├── Key Pattern: endpoint-uuid-{hash-of-params}            │
│  ├── Value: SQL query results (JSON)                        │
│  └── TTL: Configurable (default 30 minutes)                 │
│                                                             │
│  Hash: "connection-pools"                                   │
│  ├── Key Pattern: connection-uuid                           │
│  ├── Value: Connection metadata                             │
│  └── TTL: Based on connection timeout                       │
│                                                             │
└─────────────────────────────────────────────────────────────┘

🎯 Role:
- Persistent storage cho route definitions
- Cross-node route synchronization khi startup
- Response caching để improve performance
- Connection pool metadata sharing
```

### 4. **Apache Camel - Route Engine**
```
┌─────────────────────────────────────────────────────────────┐
│                 APACHE CAMEL ROUTES                         │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│  Dynamic Route Structure (per endpoint):                    │
│                                                             │
│  1. HTTP Consumer Route                                     │
│     ┌─────────────────────────────────────────────────────┐ │
│     │ from("servlet:/api/users?httpMethodRestrict=GET")    │ │
│     │   .routeId("endpoint-uuid")                         │ │
│     │   .to("direct:cache-check-uuid")                    │ │
│     └─────────────────────────────────────────────────────┘ │
│                                                             │
│  2. Cache Check Route                                       │
│     ┌─────────────────────────────────────────────────────┐ │
│     │ from("direct:cache-check-uuid")                     │ │
│     │   .choice()                                         │ │
│     │     .when(cacheEnabled)                             │ │
│     │       .to("direct:get-from-cache")                  │ │
│     │     .otherwise()                                    │ │
│     │       .to("direct:execute-uuid")                    │ │
│     └─────────────────────────────────────────────────────┘ │
│                                                             │
│  3. SQL Execution Route                                     │
│     ┌─────────────────────────────────────────────────────┐ │
│     │ from("direct:execute-uuid")                         │ │
│     │   .process(dynamicProcessor)                        │ │
│     │   .to("sql:SELECT * FROM users?dataSource=ds")     │ │
│     │   .process(jsonResponseProcessor)                   │ │
│     │   .to("direct:cache-store")                         │ │
│     └─────────────────────────────────────────────────────┘ │
│                                                             │
└─────────────────────────────────────────────────────────────┘

🎯 Role:
- Convert endpoint definitions thành executable routes
- Handle HTTP requests và routing logic
- Execute SQL queries với parameter binding
- Response processing và caching
- Error handling và circuit breaker
```

## 🚀 End-to-End Flow Sequence

### **Scenario 1: Create và Deploy New Endpoint**

```mermaid
sequenceDiagram
    participant Client as Client
    participant API as REST API
    participant Service as EndpointService  
    participant DB as PostgreSQL
    participant Builder as RouteBuilder
    participant Camel as CamelContext
    participant Kafka as Kafka
    participant Redis as Redis
    participant Node2 as Other Nodes

    Client->>API: POST /api/dynamic-endpoints
    API->>Service: createEndpoint(request)
    Service->>DB: Save endpoint definition
    DB-->>Service: Endpoint entity
    Service-->>API: EndpointDto
    API-->>Client: 201 Created

    Client->>API: POST /api/dynamic-endpoints/{id}/deploy
    API->>Service: deployEndpoint(id)
    Service->>DB: Get endpoint definition
    Service->>Builder: buildAndDeployRoute(endpoint)
    Builder->>Camel: Add route definition
    Camel->>Camel: Deploy route (HTTP endpoint active)
    Builder-->>Service: Route deployed successfully
    
    Service->>Kafka: Publish RouteDeployedEvent
    Service->>Redis: Store route definition in "active-routes"
    Service-->>API: Deployment successful
    API-->>Client: 200 OK

    Kafka->>Node2: RouteDefinitionMessage (DEPLOY)
    Node2->>Node2: Deploy route locally
    Node2->>Redis: Sync route definition
```

### **Scenario 2: Client Request tới Dynamic Endpoint**

```mermaid
sequenceDiagram
    participant Client as Client
    participant LoadBalancer as Load Balancer
    participant Camel as Apache Camel
    participant Cache as Redis Cache
    participant Processor as DynamicProcessor
    participant TargetDB as Target Database

    Client->>LoadBalancer: GET /api/users?active=true
    LoadBalancer->>Camel: Route to available node
    
    Camel->>Camel: Match servlet:/api/users route
    Camel->>Cache: Check cache for key: users-{hash}
    
    alt Cache Hit
        Cache-->>Camel: Return cached result
        Camel-->>Client: JSON response (fast)
    else Cache Miss
        Camel->>Processor: Process request parameters
        Processor->>TargetDB: Execute SQL with parameters
        TargetDB-->>Processor: Query results
        Processor->>Processor: Transform to JSON
        Processor->>Cache: Store result in cache
        Processor-->>Camel: JSON response
        Camel-->>Client: JSON response
    end
```

### **Scenario 3: Node Startup & Route Synchronization**

```mermaid
sequenceDiagram
    participant NewNode as New Node
    participant StartupManager as StartupRouteManager
    participant DistributedManager as DistributedRouteManager
    participant DB as PostgreSQL
    participant Redis as Redis
    participant Camel as CamelContext

    NewNode->>NewNode: Application startup
    
    Note over NewNode: Order 0: StartupRouteManager
    StartupManager->>DB: Get active endpoints
    loop For each active endpoint
        StartupManager->>Camel: Deploy route from database
    end
    
    Note over NewNode: Order 2: DistributedRouteManager (10s delay)
    DistributedManager->>Redis: Get all routes from "active-routes"
    loop For each route in Redis
        DistributedManager->>DistributedManager: Validate route definition
        alt Route not exists locally
            DistributedManager->>Camel: Deploy route from Redis
        else Route exists but different
            DistributedManager->>Camel: Update route
        end
    end
    
    NewNode->>NewNode: Node ready to serve traffic
```

## 🛠️ Database Schema Design

```sql
-- Database Connections Table
CREATE TABLE database_connections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    connection_name VARCHAR(255) NOT NULL UNIQUE,
    database_type VARCHAR(50) NOT NULL, -- POSTGRESQL, MYSQL, ORACLE, SQLSERVER
    jdbc_url VARCHAR(500) NOT NULL,
    username VARCHAR(255) NOT NULL,
    encrypted_password TEXT,
    max_pool_size INTEGER DEFAULT 10,
    min_idle INTEGER DEFAULT 2,
    connection_timeout INTEGER DEFAULT 30000,
    status VARCHAR(20) DEFAULT 'INACTIVE', -- ACTIVE, INACTIVE, ERROR, TESTING
    test_query VARCHAR(500),
    description TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255),
    last_tested_at TIMESTAMP,
    last_test_result TEXT
);

-- Dynamic Endpoints Table  
CREATE TABLE dynamic_endpoints (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    endpoint_name VARCHAR(255) NOT NULL,
    uri VARCHAR(500) NOT NULL,
    http_method VARCHAR(10) NOT NULL, -- GET, POST, PUT, DELETE
    description TEXT,
    sql_query TEXT NOT NULL,
    database_connection_id UUID REFERENCES database_connections(id),
    database_selection_strategy VARCHAR(50) DEFAULT 'SINGLE', -- SINGLE, ROUND_ROBIN, LOAD_BALANCED
    status VARCHAR(20) DEFAULT 'INACTIVE', -- ACTIVE, INACTIVE, DEPLOYING, ERROR
    
    -- Request/Response Schema
    request_schema JSONB,
    response_schema JSONB,
    query_parameters JSONB, -- [{"name": "active", "type": "boolean", "required": false}]
    path_parameters JSONB,  -- [{"name": "id", "type": "uuid", "required": true}]
    request_headers JSONB,  -- {"Authorization": "Bearer", "Content-Type": "application/json"}
    
    -- Processing
    pre_processor TEXT,  -- JavaScript/Groovy code
    post_processor TEXT, -- JavaScript/Groovy code  
    error_handler TEXT,  -- Error handling logic
    
    -- Performance & Security
    cache_enabled BOOLEAN DEFAULT false,
    cache_duration_seconds INTEGER DEFAULT 300,
    rate_limit_enabled BOOLEAN DEFAULT false,
    rate_limit_requests_per_minute INTEGER DEFAULT 1000,
    
    -- Audit
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255),
    version INTEGER DEFAULT 1,
    is_latest BOOLEAN DEFAULT true,
    
    UNIQUE(uri, http_method)
);

-- Indexes for Performance
CREATE INDEX idx_endpoints_status ON dynamic_endpoints(status);
CREATE INDEX idx_endpoints_uri_method ON dynamic_endpoints(uri, http_method);
CREATE INDEX idx_connections_status ON database_connections(status);
```

## ⚡ Performance & Scalability Features

### **1. Multi-Node Clustering**
- **Load Balancing**: Round-robin routing across nodes
- **Session Affinity**: None required (stateless design)
- **Auto-Discovery**: Kafka coordination cho node registration
- **Health Checks**: `/actuator/health` endpoint

### **2. Caching Strategy**
- **L1 Cache**: Caffeine in-memory cache (mỗi node)
- **L2 Cache**: Redis distributed cache (cross-node)
- **Cache Keys**: `endpoint-{uuid}-{params-hash}`
- **Invalidation**: TTL-based + manual invalidation

### **3. Connection Pooling**
- **HikariCP**: High-performance connection pooling
- **Per-Database**: Separate pools cho mỗi database connection
- **Dynamic Sizing**: Auto-scaling based on load
- **Health Monitoring**: Connection validation queries

### **4. Rate Limiting**
- **Per-Endpoint**: Configurable rate limits
- **Algorithm**: Token bucket implementation
- **Storage**: Redis counters với TTL
- **Response**: HTTP 429 Too Many Requests

## 🔧 Configuration Examples

### **Application Configuration**
```yaml
# dynamic-endpoint service configuration
dynamic-endpoint:
  auto-deployment:
    enabled: true
    delay-seconds: 3
    batch-delay-ms: 200
  startup:
    skip-redis-sync: false
    fallback-to-database: true

spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/dynamic_endpoints
    username: postgres
    password: ${DB_PASSWORD}
    hikari:
      maximum-pool-size: 20
      minimum-idle: 5
      
  data:
    redis:
      url: redis://localhost:6379
      lettuce:
        pool:
          max-active: 8
          
  kafka:
    bootstrap-servers: localhost:9092
    consumer:
      group-id: dynamic-endpoint-service
      auto-offset-reset: earliest
    producer:
      key-serializer: org.apache.kafka.common.serialization.StringSerializer
      
camel:
  springboot:
    name: dynamic-endpoint-service
  rest:
    component: servlet
    binding-mode: json
    enable-cors: true
```

### **Endpoint Definition Example**
```json
{
  "endpointName": "Get Active Users",
  "uri": "/api/users",
  "httpMethod": "GET",
  "description": "Retrieve all active users with pagination",
  "sqlQuery": "SELECT id, name, email, created_at FROM users WHERE active = :active ORDER BY created_at DESC LIMIT :limit OFFSET :offset",
  "databaseConnectionId": "550e8400-e29b-41d4-a716-446655440000",
  "queryParameters": [
    {
      "name": "active",
      "type": "boolean",
      "required": false,
      "defaultValue": "true"
    },
    {
      "name": "limit", 
      "type": "integer",
      "required": false,
      "defaultValue": "50"
    },
    {
      "name": "offset",
      "type": "integer", 
      "required": false,
      "defaultValue": "0"
    }
  ],
  "cacheEnabled": true,
  "cacheDurationSeconds": 300,
  "rateLimitEnabled": true,
  "rateLimitRequestsPerMinute": 1000
}
```

## 🚀 Deployment Strategy

### **Development Environment**
```bash
# Start infrastructure
docker-compose up -d postgres redis kafka

# Start application
mvn spring-boot:run -Dspring.profiles.active=local

# Verify health
curl http://localhost:8080/actuator/health
```

### **Production Environment (Kubernetes)**
```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: dynamic-endpoint-service
spec:
  replicas: 3
  selector:
    matchLabels:
      app: dynamic-endpoint-service
  template:
    metadata:
      labels:
        app: dynamic-endpoint-service
    spec:
      containers:
      - name: app
        image: dynamic-endpoint-service:latest
        ports:
        - containerPort: 8080
        env:
        - name: NODE_ID
          valueFrom:
            fieldRef:
              fieldPath: metadata.name
        - name: SPRING_PROFILES_ACTIVE
          value: "k8s"
        resources:
          requests:
            memory: "512Mi"
            cpu: "500m"
          limits:
            memory: "1Gi" 
            cpu: "1000m"
```

---

# Dynamic Endpoint Templates - Categories Demo

## 📋 Setup Database Connection

### 1. Create Database Connection

```bash
curl -X POST http://localhost:8080/api/database-connections \
  -H "Content-Type: application/json" \
  -d '{
    "connectionName": "PostgreSQL-Categories",
    "databaseType": "POSTGRESQL", 
    "jdbcUrl": "jdbc:postgresql://localhost:5432/camunda8",
    "username": "postgres",
    "password": "Ab@123456",
    "maxPoolSize": 20,
    "minIdle": 5,
    "connectionTimeout": 30000,
    "testQuery": "SELECT 1",
    "description": "PostgreSQL connection for categories demo"
  }'
```

**Response Example:**
```json
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "connectionName": "PostgreSQL-Categories",
  "status": "ACTIVE",
  "createdAt": "2025-07-29T15:30:00Z"
}
```

### 2. Test Database Connection

```bash
curl -X POST http://localhost:8080/api/database-connections/550e8400-e29b-41d4-a716-446655440000/test
```

---

## 🚀 Dynamic Endpoint Templates

### Template 1: GET All Categories (with Pagination)

```bash
curl -X POST http://localhost:8080/api/dynamic-endpoints \
  -H "Content-Type: application/json" \
  -d '{
    "endpointName": "Get All Categories",
    "uri": "/api/categories",
    "httpMethod": "GET",
    "description": "Retrieve all categories with optional filtering and pagination",
    "sqlQuery": "SELECT id, category_code, category_name, parent_id, description, status, created_at FROM categories WHERE (:status IS NULL OR status = :status) AND (:parent_id IS NULL OR parent_id = :parent_id) ORDER BY created_at DESC LIMIT :limit OFFSET :offset",
    "databaseConnectionId": "550e8400-e29b-41d4-a716-446655440000",
    "queryParameters": [
      {
        "name": "status",
        "type": "string",
        "required": false,
        "defaultValue": null,
        "description": "Filter by status (ACTIVE/INACTIVE)"
      },
      {
        "name": "parent_id", 
        "type": "integer",
        "required": false,
        "defaultValue": null,
        "description": "Filter by parent category ID"
      },
      {
        "name": "limit",
        "type": "integer", 
        "required": false,
        "defaultValue": "50",
        "description": "Number of records to return"
      },
      {
        "name": "offset",
        "type": "integer",
        "required": false, 
        "defaultValue": "0",
        "description": "Number of records to skip"
      }
    ],
    "cacheEnabled": true,
    "cacheDurationSeconds": 300,
    "rateLimitEnabled": true,
    "rateLimitRequestsPerMinute": 1000
  }'
```

### Template 2: GET Category by ID

```bash
curl -X POST http://localhost:8080/api/dynamic-endpoints \
  -H "Content-Type: application/json" \
  -d '{
    "endpointName": "Get Category by ID",
    "uri": "/api/categories/{id}",
    "httpMethod": "GET", 
    "description": "Retrieve a specific category by ID",
    "sqlQuery": "SELECT id, category_code, category_name, parent_id, description, status, created_at FROM categories WHERE id = :id",
    "databaseConnectionId": "550e8400-e29b-41d4-a716-446655440000",
    "pathParameters": [
      {
        "name": "id",
        "type": "integer",
        "required": true,
        "description": "Category ID"
      }
    ],
    "cacheEnabled": true,
    "cacheDurationSeconds": 600,
    "rateLimitEnabled": true,
    "rateLimitRequestsPerMinute": 2000
  }'
```

### Template 3: GET Category Hierarchy (Children)

```bash
curl -X POST http://localhost:8080/api/dynamic-endpoints \
  -H "Content-Type: application/json" \
  -d '{
    "endpointName": "Get Category Children",
    "uri": "/api/categories/{parent_id}/children",
    "httpMethod": "GET",
    "description": "Get all child categories of a parent category",
    "sqlQuery": "WITH RECURSIVE category_tree AS (SELECT id, category_code, category_name, parent_id, description, status, created_at, 0 as level FROM categories WHERE id = :parent_id UNION ALL SELECT c.id, c.category_code, c.category_name, c.parent_id, c.description, c.status, c.created_at, ct.level + 1 FROM categories c INNER JOIN category_tree ct ON c.parent_id = ct.id WHERE ct.level < :max_depth) SELECT * FROM category_tree WHERE level > 0 ORDER BY level, category_name",
    "databaseConnectionId": "550e8400-e29b-41d4-a716-446655440000",
    "pathParameters": [
      {
        "name": "parent_id", 
        "type": "integer",
        "required": true,
        "description": "Parent category ID"
      }
    ],
    "queryParameters": [
      {
        "name": "max_depth",
        "type": "integer",
        "required": false,
        "defaultValue": "3",
        "description": "Maximum depth for recursive query"
      }
    ],
    "cacheEnabled": true,
    "cacheDurationSeconds": 900,
    "rateLimitEnabled": true,
    "rateLimitRequestsPerMinute": 500
  }'
```

### Template 4: POST Create Category

```bash
curl -X POST http://localhost:8080/api/dynamic-endpoints \
  -H "Content-Type: application/json" \
  -d '{
    "endpointName": "Create New Category",
    "uri": "/api/categories",
    "httpMethod": "POST",
    "description": "Create a new category",
    "sqlQuery": "INSERT INTO categories (category_code, category_name, parent_id, description, status) VALUES (:category_code, :category_name, :parent_id, :description, COALESCE(:status, '\''ACTIVE'\'')) RETURNING id, category_code, category_name, parent_id, description, status, created_at",
    "databaseConnectionId": "550e8400-e29b-41d4-a716-446655440000",
    "requestHeaders": {
      "Content-Type": "application/json"
    },
    "queryParameters": [
      {
        "name": "category_code",
        "type": "string",
        "required": true,
        "description": "Unique category code (max 20 chars)"
      },
      {
        "name": "category_name",
        "type": "string", 
        "required": true,
        "description": "Category name (max 100 chars)"
      },
      {
        "name": "parent_id",
        "type": "integer",
        "required": false,
        "defaultValue": null,
        "description": "Parent category ID (optional)"
      },
      {
        "name": "description",
        "type": "string",
        "required": false,
        "defaultValue": null,
        "description": "Category description"
      },
      {
        "name": "status",
        "type": "string",
        "required": false,
        "defaultValue": "ACTIVE",
        "description": "Category status (ACTIVE/INACTIVE)"
      }
    ],
    "cacheEnabled": false,
    "rateLimitEnabled": true,
    "rateLimitRequestsPerMinute": 100
  }'
```

### Template 5: PUT Update Category

```bash
curl -X POST http://localhost:8080/api/dynamic-endpoints \
  -H "Content-Type: application/json" \
  -d '{
    "endpointName": "Update Category",
    "uri": "/api/categories/{id}",
    "httpMethod": "PUT",
    "description": "Update an existing category",
    "sqlQuery": "UPDATE categories SET category_name = COALESCE(:category_name, category_name), parent_id = COALESCE(:parent_id, parent_id), description = COALESCE(:description, description), status = COALESCE(:status, status) WHERE id = :id RETURNING id, category_code, category_name, parent_id, description, status, created_at",
    "databaseConnectionId": "550e8400-e29b-41d4-a716-446655440000",
    "pathParameters": [
      {
        "name": "id",
        "type": "integer",
        "required": true,
        "description": "Category ID to update"
      }
    ],
    "queryParameters": [
      {
        "name": "category_name",
        "type": "string",
        "required": false,
        "description": "New category name"
      },
      {
        "name": "parent_id", 
        "type": "integer",
        "required": false,
        "description": "New parent category ID"
      },
      {
        "name": "description",
        "type": "string",
        "required": false,
        "description": "New description"
      },
      {
        "name": "status",
        "type": "string",
        "required": false,
        "description": "New status (ACTIVE/INACTIVE)"
      }
    ],
    "cacheEnabled": false,
    "rateLimitEnabled": true,
    "rateLimitRequestsPerMinute": 200
  }'
```

### Template 6: DELETE Category (Soft Delete)

```bash
curl -X POST http://localhost:8080/api/dynamic-endpoints \
  -H "Content-Type: application/json" \
  -d '{
    "endpointName": "Delete Category",
    "uri": "/api/categories/{id}",
    "httpMethod": "DELETE",
    "description": "Soft delete category by setting status to INACTIVE",
    "sqlQuery": "UPDATE categories SET status = '\''INACTIVE'\'' WHERE id = :id RETURNING id, category_code, category_name, status",
    "databaseConnectionId": "550e8400-e29b-41d4-a716-446655440000",
    "pathParameters": [
      {
        "name": "id",
        "type": "integer", 
        "required": true,
        "description": "Category ID to delete"
      }
    ],
    "cacheEnabled": false,
    "rateLimitEnabled": true,
    "rateLimitRequestsPerMinute": 50
  }'
```

### Template 7: GET Active Categories Only

```bash
curl -X POST http://localhost:8080/api/dynamic-endpoints \
  -H "Content-Type: application/json" \
  -d '{
    "endpointName": "Get Active Categories",
    "uri": "/api/categories/active",
    "httpMethod": "GET",
    "description": "Retrieve only active categories",
    "sqlQuery": "SELECT id, category_code, category_name, parent_id, description, status, created_at FROM categories WHERE status = '\''ACTIVE'\'' ORDER BY category_name ASC",
    "databaseConnectionId": "550e8400-e29b-41d4-a716-446655440000",
    "cacheEnabled": true,
    "cacheDurationSeconds": 600,
    "rateLimitEnabled": true,
    "rateLimitRequestsPerMinute": 1500
  }'
```

### Template 8: GET Categories Count by Status

```bash
curl -X POST http://localhost:8080/api/dynamic-endpoints \
  -H "Content-Type: application/json" \
  -d '{
    "endpointName": "Get Categories Statistics",
    "uri": "/api/categories/stats",
    "httpMethod": "GET",
    "description": "Get count of categories grouped by status",
    "sqlQuery": "SELECT status, COUNT(*) as count, COUNT(CASE WHEN parent_id IS NULL THEN 1 END) as root_categories, COUNT(CASE WHEN parent_id IS NOT NULL THEN 1 END) as child_categories FROM categories GROUP BY status ORDER BY status",
    "databaseConnectionId": "550e8400-e29b-41d4-a716-446655440000",
    "cacheEnabled": true,
    "cacheDurationSeconds": 300,
    "rateLimitEnabled": true,
    "rateLimitRequestsPerMinute": 1000
  }'
```

---

## 🔧 Deployment Commands

### Deploy All Endpoints

Save all endpoint IDs from creation responses, then:

```bash
# Get list of all endpoints
curl -X GET http://localhost:8080/api/dynamic-endpoints/active

# Deploy individual endpoint
curl -X POST http://localhost:8080/api/dynamic-endpoints/{endpoint-id}/deploy

# Or bulk deploy (assuming you have endpoint IDs)
curl -X POST http://localhost:8080/api/dynamic-endpoints/bulk-deploy \
  -H "Content-Type: application/json" \
  -d '{
    "endpointIds": [
      "endpoint-id-1",
      "endpoint-id-2", 
      "endpoint-id-3",
      "endpoint-id-4",
      "endpoint-id-5",
      "endpoint-id-6",
      "endpoint-id-7",
      "endpoint-id-8"
    ]
  }'
```

---

## 🧪 Test Dynamic Endpoints

### 1. Test Get All Categories

```bash
# Basic request
curl -X GET "http://localhost:8080/api/categories"

# With filters
curl -X GET "http://localhost:8080/api/categories?status=ACTIVE&limit=10&offset=0"

# With parent_id filter
curl -X GET "http://localhost:8080/api/categories?parent_id=1&limit=20"
```

### 2. Test Get Category by ID

```bash
curl -X GET "http://localhost:8080/api/categories/1"
```

### 3. Test Create Category

```bash
curl -X POST "http://localhost:8080/api/categories" \
  -H "Content-Type: application/json" \
  -d "category_code=TECH&category_name=Technology&description=Technology%20related%20categories&status=ACTIVE"
```

### 4. Test Update Category

```bash
curl -X PUT "http://localhost:8080/api/categories/1" \
  -H "Content-Type: application/json" \
  -d "category_name=Updated%20Technology&description=Updated%20description"
```

### 5. Test Category Hierarchy

```bash
curl -X GET "http://localhost:8080/api/categories/1/children?max_depth=2"
```

### 6. Test Statistics

```bash
curl -X GET "http://localhost:8080/api/categories/stats"
```

### 7. Test Active Categories

```bash
curl -X GET "http://localhost:8080/api/categories/active"
```

### 8. Test Soft Delete

```bash
curl -X DELETE "http://localhost:8080/api/categories/1"
```

---

## 📊 Sample Data for Testing

### Insert Sample Categories

```sql
-- Root categories
INSERT INTO categories (category_code, category_name, description, status) VALUES
('TECH', 'Technology', 'Technology and software related', 'ACTIVE'),
('BUSINESS', 'Business', 'Business and finance related', 'ACTIVE'),
('EDUCATION', 'Education', 'Educational content and courses', 'ACTIVE'),
('HEALTH', 'Health', 'Health and wellness', 'INACTIVE');

-- Child categories
INSERT INTO categories (category_code, category_name, parent_id, description, status) VALUES
('TECH_WEB', 'Web Development', 1, 'Web development technologies', 'ACTIVE'),
('TECH_MOBILE', 'Mobile Development', 1, 'Mobile app development', 'ACTIVE'),
('TECH_AI', 'Artificial Intelligence', 1, 'AI and machine learning', 'ACTIVE'),
('BUS_FINANCE', 'Finance', 2, 'Financial services and products', 'ACTIVE'),
('BUS_MARKETING', 'Marketing', 2, 'Marketing and advertising', 'ACTIVE'),
('EDU_ONLINE', 'Online Courses', 3, 'Online learning platforms', 'ACTIVE');

-- Sub-child categories
INSERT INTO categories (category_code, category_name, parent_id, description, status) VALUES
('WEB_FRONTEND', 'Frontend', 5, 'Frontend web technologies', 'ACTIVE'),
('WEB_BACKEND', 'Backend', 5, 'Backend web technologies', 'ACTIVE'),
('MOBILE_IOS', 'iOS Development', 6, 'iOS app development', 'ACTIVE'),
('MOBILE_ANDROID', 'Android Development', 6, 'Android app development', 'ACTIVE');
```

---

## 🔍 Monitoring & Validation

### Check Endpoint Status

```bash
curl -X GET http://localhost:8080/api/dynamic-endpoints/{endpoint-id}/status
```

### Test Endpoint Functionality

```bash
curl -X POST http://localhost:8080/api/dynamic-endpoints/{endpoint-id}/test \
  -H "Content-Type: application/json" \
  -d '{
    "requestBody": {},
    "queryParameters": {
      "status": "ACTIVE",
      "limit": "5"
    },
    "pathParameters": {}
  }'
```

### Validate Endpoint Configuration

```bash
curl -X POST http://localhost:8080/api/dynamic-endpoints/validate \
  -H "Content-Type: application/json" \
  -d '{
    "uri": "/api/categories",
    "httpMethod": "GET",
    "sqlQuery": "SELECT * FROM categories WHERE status = :status",
    "databaseConnectionId": "550e8400-e29b-41d4-a716-446655440000"
  }'
```

---

## 📈 Performance Testing

### Load Test Script (using curl)

```bash
#!/bin/bash
echo "Starting load test..."

for i in {1..100}; do
  curl -s -X GET "http://localhost:8080/api/categories?limit=10" > /dev/null &
  curl -s -X GET "http://localhost:8080/api/categories/active" > /dev/null &
  curl -s -X GET "http://localhost:8080/api/categories/stats" > /dev/null &
done

wait
echo "Load test completed!"
```

### Check Cache Performance

```bash
# First request (cache miss)
time curl -X GET "http://localhost:8080/api/categories/active"

# Second request (cache hit)  
time curl -X GET "http://localhost:8080/api/categories/active"
```

---

**Demo Templates Created**: 8 endpoints  
**Database**: PostgreSQL with categories table  
**Features Demonstrated**: CRUD operations, hierarchical queries, caching, rate limiting, validation