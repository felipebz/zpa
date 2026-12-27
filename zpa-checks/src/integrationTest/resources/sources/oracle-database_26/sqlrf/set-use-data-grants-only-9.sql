-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/set-use-data-grants-only.html
CREATE VIEW hr.employees_personal_info
   AS SELECT name, phone_number, email
   FROM hr.employees_view;