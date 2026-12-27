-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/SELECT.html
SELECT department_id, *, department_name AS display_name
  FROM departments
  WHERE department_id = 10;