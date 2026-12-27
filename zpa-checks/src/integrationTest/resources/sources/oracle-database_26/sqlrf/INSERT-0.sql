-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/INSERT.html
INSERT INTO departments
  (department_id, department_name, manager_id, location_id)
SELECT 300, *
  FROM (SELECT department_name, manager_id, location_id
          FROM departments
         WHERE department_id = 10) d;