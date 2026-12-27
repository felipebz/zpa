-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/ora_is_column_authorized.html
SELECT name,
       DECODE (ORA_IS_COLUMN_AUTHORIZED(ssn), false,
                '000-00-0000', true, ssn) ssn, email, manager
FROM hr.employees;