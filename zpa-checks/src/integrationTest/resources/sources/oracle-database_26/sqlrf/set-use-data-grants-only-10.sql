-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/set-use-data-grants-only.html
CREATE OR REPLACE DATA GRANT
  app_admin.EmployeesPersonalInfoGrant AS
  SELECT
  ON hr.employees_personal_info
  WHERE name = ORA_END_USER_CONTEXT.username
  TO app_employee_role;