-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/CREATE-MACRO.html
CREATE DATA GRANT employee_read_access AS SELECT
  ON hr.employees
  WHERE employee_access(80, 10000)
  TO analyst_data_role;