-- Read-only operator audit. Run separately against development and production.
-- Do not paste connection strings, passwords or result rows into public reports.
BEGIN READ ONLY;
SELECT current_database() AS database_name, current_user AS runtime_role;
SELECT rolname, rolsuper, rolcreatedb, rolcreaterole, rolreplication, rolbypassrls
FROM pg_roles WHERE rolname = current_user;
SELECT has_schema_privilege(current_user, current_schema(), 'CREATE') AS can_create_in_app_schema,
       has_database_privilege(current_user, current_database(), 'CREATE') AS can_create_schemas;
SELECT schemaname, count(*) AS owned_tables
FROM pg_tables WHERE tableowner = current_user GROUP BY schemaname;
ROLLBACK;
-- Target state: runtime role is not superuser/createdb/createrole/replication/
-- bypassrls or schema owner. Migrations use a distinct DDL credential/deploy step.
-- A DBA must plan that split before switching off startup Flyway; doing either
-- independently can break deployment. Network/private-DB access is audited in
-- the hosting dashboard, not inferred from these database role queries.
