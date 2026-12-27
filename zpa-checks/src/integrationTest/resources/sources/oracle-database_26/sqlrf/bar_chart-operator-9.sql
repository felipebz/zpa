-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/bar_chart-operator.html
SELECT COUNT(1),
       BAR_CHART(sal/50, 100, 0, 4, '|')
FROM emp
GROUP BY BAR_CHART(sal/50, 100, 0, 4, '|');