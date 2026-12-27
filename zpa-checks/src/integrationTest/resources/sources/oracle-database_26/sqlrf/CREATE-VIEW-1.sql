-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/CREATE-VIEW.html
CREATE VIEW department_details
  (department_id_copy, department_id, department_name,
   manager_id, location_id) AS
  SELECT department_id, *
    FROM departments;