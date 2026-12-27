-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/drop-data-grant.html
CREATE OR REPLACE DATA GRANT
  app_admin.ManagerDirectReports AS
  SELECT (ALL COLUMNS EXCEPT ssn)
  ON hr.employees
  WHERE manager = ORA_APP_USER.username
  TO app_manager_role;