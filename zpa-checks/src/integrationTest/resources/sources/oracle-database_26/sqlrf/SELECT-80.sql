-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/SELECT.html
SELECT ename, sal
FROM emp
ORDER BY sal DESC
FETCH APPROX FIRST 3 ROWS ONLY ACCURACY 95
FOR UPDATE;