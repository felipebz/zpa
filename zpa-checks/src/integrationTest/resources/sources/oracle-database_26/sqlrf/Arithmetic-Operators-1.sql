-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/Arithmetic-Operators.html
SELECT *
  FROM employees
  WHERE -salary < 0
  ORDER BY employee_id;