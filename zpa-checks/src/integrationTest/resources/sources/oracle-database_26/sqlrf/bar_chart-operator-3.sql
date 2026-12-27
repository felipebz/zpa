-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/bar_chart-operator.html
SELECT BAR_CHART(sal > 2000) "A",
       BAR_CHART(comm IS NOT NULL) "B",
       BAR_CHART(job = 'MANAGER') "C"
FROM emp;