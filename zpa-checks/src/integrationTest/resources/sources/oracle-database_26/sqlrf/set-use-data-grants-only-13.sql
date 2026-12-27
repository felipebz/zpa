-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/set-use-data-grants-only.html
CREATE OR REPLACE DATA GRANT
  app_admin.EmployeesViewGrant AS
  SELECT (name, phone_number, email)
  ON hr.employees_view
  WHERE name = ORA_END_USER_CONTEXT.username
  TO app_employee_role;