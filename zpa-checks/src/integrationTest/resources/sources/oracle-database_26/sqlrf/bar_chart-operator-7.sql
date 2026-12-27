-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/bar_chart-operator.html
SELECT employee_id, salary,
       BAR_CHART(salary, 25000, 0, 20, '#') AS salary_chart
FROM employees
ORDER BY salary;