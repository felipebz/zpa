-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/bar_chart-operator.html
SELECT ename,
       BAR_CHART(sal/50, 100, 0, 20, '|')
FROM emp
ORDER BY 2;