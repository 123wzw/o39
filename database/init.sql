-- ========================================
-- 城市地下管网3D可视化系统数据库初始化脚本
-- PostgreSQL + PostGIS
-- ========================================

-- 创建数据库
-- CREATE DATABASE pipe3d;
-- \c pipe3d;

-- 启用PostGIS扩展
CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS postgis_topology;
CREATE EXTENSION IF NOT EXISTS postgis_sfcgal;

-- ========================================
-- 管网表
-- ========================================
CREATE TABLE IF NOT EXISTS pipe_network (
    id SERIAL PRIMARY KEY,
    pipe_code VARCHAR(50) UNIQUE NOT NULL,
    pipe_name VARCHAR(100),
    pipe_type VARCHAR(50) NOT NULL,
    diameter NUMERIC(10,2),
    material VARCHAR(50),
    depth NUMERIC(10,2),
    pressure_level VARCHAR(20),
    geometry geometry(LineStringZ, 4326),
    start_point geometry(PointZ, 4326),
    end_point geometry(PointZ, 4326),
    length NUMERIC(12,2),
    status VARCHAR(20),
    installation_date TIMESTAMP,
    last_inspection_date TIMESTAMP,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 创建空间索引
CREATE INDEX IF NOT EXISTS idx_pipe_network_geometry ON pipe_network USING GIST(geometry);
CREATE INDEX IF NOT EXISTS idx_pipe_network_start ON pipe_network USING GIST(start_point);
CREATE INDEX IF NOT EXISTS idx_pipe_network_end ON pipe_network USING GIST(end_point);

-- ========================================
-- 管网节点/检查井表
-- ========================================
CREATE TABLE IF NOT EXISTS pipe_node (
    id SERIAL PRIMARY KEY,
    node_code VARCHAR(50) UNIQUE NOT NULL,
    node_name VARCHAR(100),
    node_type VARCHAR(50),
    geometry geometry(PointZ, 4326),
    elevation NUMERIC(10,2),
    depth NUMERIC(10,2),
    diameter NUMERIC(10,2),
    material VARCHAR(50),
    status VARCHAR(20),
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_pipe_node_geometry ON pipe_node USING GIST(geometry);

-- ========================================
-- 故障点表
-- ========================================
CREATE TABLE IF NOT EXISTS fault_point (
    id SERIAL PRIMARY KEY,
    fault_code VARCHAR(50) UNIQUE NOT NULL,
    fault_type VARCHAR(50),
    fault_level VARCHAR(20),
    description TEXT,
    geometry geometry(PointZ, 4326),
    pipe_id INTEGER REFERENCES pipe_network(id),
    pipe_code VARCHAR(50),
    distance_from_start NUMERIC(10,2),
    status VARCHAR(20),
    report_time TIMESTAMP,
    repair_time TIMESTAMP,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_fault_point_geometry ON fault_point USING GIST(geometry);
CREATE INDEX IF NOT EXISTS idx_fault_point_pipe ON fault_point(pipe_id);

-- ========================================
-- BIM模型表
-- ========================================
CREATE TABLE IF NOT EXISTS bim_model (
    id SERIAL PRIMARY KEY,
    model_name VARCHAR(200) NOT NULL,
    model_type VARCHAR(50),
    file_path VARCHAR(500),
    file_size BIGINT,
    file_format VARCHAR(20),
    center_longitude NUMERIC(15,10),
    center_latitude NUMERIC(15,10),
    center_height NUMERIC(10,2),
    rotation_x NUMERIC(10,4),
    rotation_y NUMERIC(10,4),
    rotation_z NUMERIC(10,4),
    scale NUMERIC(10,4) DEFAULT 1.0,
    description TEXT,
    status VARCHAR(20),
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- ========================================
-- 插入示例数据
-- ========================================

-- 插入示例管网数据
INSERT INTO pipe_network (pipe_code, pipe_name, pipe_type, diameter, material, depth, pressure_level, status) VALUES
('WATER_001', '主供水管道A1', 'WATER', 0.6, 'PVC', 2.5, 'HIGH', 'ACTIVE'),
('WATER_002', '主供水管道A2', 'WATER', 0.4, 'PVC', 2.0, 'MEDIUM', 'ACTIVE'),
('SEWER_001', '污水管道B1', 'SEWER', 0.8, 'CONCRETE', 3.0, 'LOW', 'ACTIVE'),
('GAS_001', '燃气管道C1', 'GAS', 0.3, 'STEEL', 1.8, 'HIGH', 'ACTIVE'),
('ELECTRIC_001', '电力管道D1', 'ELECTRIC', 1.0, 'CONCRETE', 1.5, 'NONE', 'ACTIVE');

-- 更新管道几何信息（北京市中心区域示例）
UPDATE pipe_network SET
    geometry = ST_GeomFromText('LINESTRING Z (116.390000 39.900000 0, 116.391000 39.900000 0, 116.391000 39.901000 0', 4326),
    start_point = ST_GeomFromText('POINT Z (116.390000 39.900000 0)', 4326),
    end_point = ST_GeomFromText('POINT Z (116.391000 39.901000 0)', 4326),
    length = ST_Length(ST_GeogFromWKB(ST_AsEWKB(geometry)))
WHERE pipe_code = 'WATER_001';

-- 插入示例故障点
INSERT INTO fault_point (fault_code, fault_type, fault_level, description, pipe_code, status) VALUES
('FLT_001', 'LEAK', 'HIGH', '管道腐蚀泄漏', 'WATER_001', 'REPORTED');

UPDATE fault_point SET
    geometry = ST_SetSRID(ST_MakePoint(116.390500, 39.900500, 0), 4326),
    pipe_id = (SELECT id FROM pipe_network WHERE pipe_code = 'WATER_001')
WHERE fault_code = 'FLT_001';

-- 创建视图：管网统计视图
CREATE OR REPLACE VIEW v_pipe_network_stats AS
SELECT
    pipe_type,
    COUNT(*) as pipe_count,
    SUM(ST_Length(ST_Transform(geometry, 3857)) as total_length_meters
FROM pipe_network
GROUP BY pipe_type;

-- 创建函数：查找附近管道
CREATE OR REPLACE FUNCTION find_nearby_pipes(
    lon double precision,
    lat double precision,
    height double precision,
    dist double precision
)
RETURNS SETOF pipe_network AS $$
BEGIN
    RETURN QUERY
    SELECT *
    FROM pipe_network
    WHERE ST_DWithin(
        geometry,
        ST_SetSRID(ST_MakePoint(lon, lat, height), 4326)::geography,
        dist
    );
END;
$$ LANGUAGE plpgsql;

-- 创建触发器：自动更新update_time字段
CREATE OR REPLACE FUNCTION update_modified_column()
RETURNS TRIGGER AS $$
BEGIN
    NEW.update_time = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER update_pipe_network_modtime
    BEFORE UPDATE ON pipe_network
    FOR EACH ROW EXECUTE FUNCTION update_modified_column();

CREATE TRIGGER update_pipe_node_modtime
    BEFORE UPDATE ON pipe_node
    FOR EACH ROW EXECUTE FUNCTION update_modified_column();

CREATE TRIGGER update_fault_point_modtime
    BEFORE UPDATE ON fault_point
    FOR EACH ROW EXECUTE FUNCTION update_modified_column();

CREATE TRIGGER update_bim_model_modtime
    BEFORE UPDATE ON bim_model
    FOR EACH ROW EXECUTE FUNCTION update_modified_column();

-- 创建用户和权限
-- CREATE USER pipe3d_user WITH PASSWORD 'pipe3d_pass';
-- GRANT ALL PRIVILEGES ON DATABASE pipe3d TO pipe3d_user;
-- GRANT ALL PRIVILEGES ON ALL TABLES IN SCHEMA public TO pipe3d_user;
-- GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO pipe3d_user;

