-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/bar_chart-operator.html
SELECT employee_id,
       BAR_CHART(salary >= 10000, 1, 0, 1, '#') AS high_salary
FROM employees;