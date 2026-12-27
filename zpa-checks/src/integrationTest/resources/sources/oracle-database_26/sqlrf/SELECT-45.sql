-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/SELECT.html
SELECT SYSDATE, UPPER(department_name) AS upper_name, *
  FROM departments
  WHERE department_id = 10;