-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/bar_chart-operator.html
SELECT sal, BAR_CHART(sal/50, 100, 0, 10, '#')
FROM emp;