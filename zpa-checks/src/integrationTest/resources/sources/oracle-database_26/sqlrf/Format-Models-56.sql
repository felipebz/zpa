-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/Format-Models.html
SELECT last_name employee, TO_CHAR(salary, '$99,990.99')
  FROM hr.employees
  WHERE department_id = 80;