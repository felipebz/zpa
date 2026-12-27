-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/SELECT.html
WITH dept_data
  (department_id_copy, department_id, department_name,
   manager_id, location_id) AS
  (SELECT department_id, *
     FROM departments)
SELECT department_id_copy, department_name
  FROM dept_data;