-- Creates a read-only PostgreSQL role for schema introspection by tooling (the
-- `postgres` MCP server declared in .mcp.json).
-- Mounted into /docker-entrypoint-initdb.d/ by docker-compose.yaml: it runs once, when
-- the container initializes an empty data volume.
--
-- The role can read the schema and the Flyway migration history. It cannot write.
-- Tables are created later by Flyway as the `postgres` user, hence the default
-- privileges rather than grants on existing tables.

CREATE ROLE claude_readonly LOGIN PASSWORD 'readonly';
GRANT CONNECT ON DATABASE poscleandb TO claude_readonly;
GRANT USAGE ON SCHEMA public TO claude_readonly;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON TABLES TO claude_readonly;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON SEQUENCES TO claude_readonly;
