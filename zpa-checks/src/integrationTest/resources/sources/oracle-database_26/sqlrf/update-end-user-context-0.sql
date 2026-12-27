-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/update-end-user-context.html
UPDATE END_USER_CONTEXT t SET t.CONTEXT.emp_id = 3

  WHERE owner = 'HR' and name = 'HCM';