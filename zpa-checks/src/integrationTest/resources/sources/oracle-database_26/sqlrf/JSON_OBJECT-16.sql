-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/JSON_OBJECT.html
SELECT JSON_OBJECT(eMail)
FROM employees
WHERE employee_id = 140;