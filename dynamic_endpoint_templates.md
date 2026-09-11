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