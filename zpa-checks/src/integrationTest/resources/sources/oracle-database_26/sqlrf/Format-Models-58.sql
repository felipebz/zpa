-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/Format-Models.html
    SELECT last_name employee, TO_CHAR(hire_date,'fmMonth DD, YYYY') hiredate
      FROM hr.employees
      WHERE department_id = 20;