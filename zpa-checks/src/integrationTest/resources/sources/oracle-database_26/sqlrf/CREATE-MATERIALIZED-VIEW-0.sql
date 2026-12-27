-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/CREATE-MATERIALIZED-VIEW.html
CREATE MATERIALIZED VIEW department_names_mv
  (department_name_copy, department_id, department_name,
   manager_id, location_id) AS
SELECT department_name, *
FROM departments;