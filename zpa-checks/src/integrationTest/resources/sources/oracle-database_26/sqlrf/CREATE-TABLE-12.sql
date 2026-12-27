-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/CREATE-TABLE.html
CREATE TABLE department_snapshot AS
  SELECT *, d.department_name AS display_name
    FROM departments d;