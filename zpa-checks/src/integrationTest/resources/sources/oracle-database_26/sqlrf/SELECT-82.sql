-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/SELECT.html
SELECT ename, sal
FROM emp
ORDER BY sal
FETCH FIRST 1 PARTITION BY deptno, 3 ROWS ONLY
FOR UPDATE;