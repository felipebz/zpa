-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/CREATE-MACRO.html
SELECT *
FROM scott.emp e
WHERE check_title('clerk');