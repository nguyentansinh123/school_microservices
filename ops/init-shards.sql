\set ON_ERROR_STOP on
CREATE EXTENSION IF NOT EXISTS citus;
SELECT citus_add_node(host, 5432)
FROM (VALUES ('worker1'), ('worker2')) AS workers(host)
WHERE NOT EXISTS (SELECT FROM pg_dist_node WHERE nodename = host);
CREATE TABLE IF NOT EXISTS attendance_analytics (
    id uuid PRIMARY KEY, course_id uuid NOT NULL, course_name varchar(255),
    date date NOT NULL, total_students bigint, present_count bigint,
    absent_count bigint, late_count bigint, excused_count bigint,
    attendance_rate double precision, created_at timestamp NOT NULL, updated_at timestamp
);
SET citus.shard_count = 16;
SELECT create_distributed_table('attendance_analytics', 'id')
WHERE NOT EXISTS (SELECT FROM pg_dist_partition WHERE logicalrelid = 'attendance_analytics'::regclass);
CREATE INDEX IF NOT EXISTS attendance_course_date ON attendance_analytics(course_id, date);

-- The coordinator also hosts the three transactional databases in this local stack.
SELECT format('CREATE DATABASE %I', db)
FROM (VALUES ('auth_db'), ('student_db'), ('course_db')) AS services(db)
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = db)
\gexec
