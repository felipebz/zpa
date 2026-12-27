-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/Literals.html
SELECT *
  FROM my_table
  WHERE TRUNC(datecol) = DATE '2026-06-18';