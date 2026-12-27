-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/set-use-data-grants-only.html
CREATE OR REPLACE DATA GRANT app_admin.EmployeesViewGrant
  AS
  SELECT
  ON hr.employees_view
  TO app_employee_role;