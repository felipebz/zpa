-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/CREATE-MACRO.html
SELECT *
FROM staff_in_dept(deptno => 10)
WHERE job = 'CLERK';