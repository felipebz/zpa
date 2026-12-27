-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/bar_chart-operator.html
SELECT ename,
       BAR_CHART(sal/50, 33, 0, 10, '🟢') ||
       BAR_CHART(sal/50, 66, 34, 10, '🟡') ||
       BAR_CHART(sal/50, 100, 67, 10, '🔴')
FROM emp;