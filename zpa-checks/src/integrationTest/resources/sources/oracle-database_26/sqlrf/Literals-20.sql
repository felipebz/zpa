-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/Literals.html
SELECT *
  FROM my_table
  WHERE datecol > TO_DATE('01-JUN-26', 'DD-MON-YY');