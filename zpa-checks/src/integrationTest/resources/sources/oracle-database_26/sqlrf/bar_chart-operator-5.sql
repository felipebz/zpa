-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/bar_chart-operator.html
SELECT ename,
       BAR_CHART(sal/50, 100, 0, 20,
         CASE
           WHEN job = 'CLERK' THEN '📁'
           WHEN job = 'MANAGER' THEN '😡'
           WHEN job = 'SALESMAN' THEN '💰'
           WHEN job = 'ANALYST' THEN '📓'
           WHEN job = 'PRESIDENT' THEN '🍺'
           ELSE '*'
         END)
FROM emp;