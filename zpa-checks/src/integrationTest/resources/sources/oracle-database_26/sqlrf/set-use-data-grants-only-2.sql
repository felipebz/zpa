-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/set-use-data-grants-only.html
CREATE OR REPLACE DATA GRANT
  app_admin.EmployeesOwnRecord AS
  SELECT
  ON hr.employees
  WHERE name = ORA_END_USER_CONTEXT.username
  TO app_employee_role;