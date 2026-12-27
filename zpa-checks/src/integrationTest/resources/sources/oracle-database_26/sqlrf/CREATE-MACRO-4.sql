-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/CREATE-MACRO.html
SELECT *
FROM employee_pay_summary(hr.employees, 'SA_REP');
WITH employee_data AS (
  SELECT job_id, salary, department_id
  FROM hr.employees
)
SELECT *
FROM employee_pay_summary(employee_data, 'SA_REP');