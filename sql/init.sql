-- Create database
CREATE DATABASE IF NOT EXISTS dynamic_endpoints;

-- Use the database
\c dynamic_endpoints;

-- Create database_connections table
CREATE TABLE IF NOT EXISTS database_connections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    connection_name VARCHAR(100) NOT NULL UNIQUE,
    driver_class_name VARCHAR(255) NOT NULL,
    jdbc_url VARCHAR(500) NOT NULL,
    username VARCHAR(100) NOT NULL,
    encrypted_password VARCHAR(255) NOT NULL,
    database_type VARCHAR(50) NOT NULL,
    max_pool_size INTEGER DEFAULT 10,
    min_idle INTEGER DEFAULT 2,
    connection_timeout BIGINT DEFAULT 30000,
    status VARCHAR(20) NOT NULL DEFAULT 'INACTIVE',
    test_query VARCHAR(255),
    description TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
                             created_by VARCHAR(100),
    last_tested_at TIMESTAMP WITH TIME ZONE,
                             last_test_result TEXT
                             );

-- Create indexes for database_connections
CREATE INDEX IF NOT EXISTS idx_database_connections_status ON database_connections(status);
CREATE INDEX IF NOT EXISTS idx_database_connections_type ON database_connections(database_type);
CREATE INDEX IF NOT EXISTS idx_database_connections_name ON database_connections(connection_name);

-- Create dynamic_endpoints table
CREATE TABLE IF NOT EXISTS dynamic_endpoints (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    endpoint_name VARCHAR(100) NOT NULL,
    uri VARCHAR(255) NOT NULL,
    http_method VARCHAR(10) NOT NULL,
    description TEXT,
    route_definition TEXT,
    sql_query TEXT,
    database_connection_id UUID,
    request_schema TEXT,
    response_schema TEXT,
    query_parameters TEXT,
    path_parameters TEXT,
    request_headers TEXT,
    pre_processor TEXT,
    post_processor TEXT,
    error_handler TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'INACTIVE',
    cache_enabled BOOLEAN DEFAULT FALSE,
    cache_duration_seconds INTEGER DEFAULT 300,
    rate_limit_enabled BOOLEAN DEFAULT FALSE,
    rate_limit_requests_per_minute INTEGER DEFAULT 60,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
                             created_by VARCHAR(100),
    version INTEGER DEFAULT 1,
    is_latest BOOLEAN DEFAULT TRUE,

    CONSTRAINT unique_uri_method UNIQUE(uri, http_method),
    CONSTRAINT fk_database_connection FOREIGN KEY (database_connection_id)
    REFERENCES database_connections(id) ON DELETE SET NULL
    );

-- Create indexes for dynamic_endpoints
CREATE INDEX IF NOT EXISTS idx_dynamic_endpoints_status ON dynamic_endpoints(status);
CREATE INDEX IF NOT EXISTS idx_dynamic_endpoints_uri ON dynamic_endpoints(uri);
CREATE INDEX IF NOT EXISTS idx_dynamic_endpoints_method ON dynamic_endpoints(http_method);
CREATE INDEX IF NOT EXISTS idx_dynamic_endpoints_name ON dynamic_endpoints(endpoint_name);
CREATE INDEX IF NOT EXISTS idx_dynamic_endpoints_db_conn ON dynamic_endpoints(database_connection_id);

-- Insert sample data
INSERT INTO database_connections (
    connection_name,
    database_type,
    driver_class_name,
    jdbc_url,
    username,
    encrypted_password,
    test_query,
    description,
    status
) VALUES (
             'Sample PostgreSQL Connection',
             'POSTGRESQL',
             'org.postgresql.Driver',
             'jdbc:postgresql://postgres:5432/dynamic_endpoints',
             'postgres',
             '$2a$10$example_encrypted_password',
             'SELECT 1',
             'Sample database connection for testing',
             'ACTIVE'
         ) ON CONFLICT (connection_name) DO NOTHING;