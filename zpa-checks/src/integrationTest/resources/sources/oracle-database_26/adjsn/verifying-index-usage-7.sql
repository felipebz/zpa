-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/verifying-index-usage.html
SELECT * FROM TABLE(DBMS_XPLAN.DISPLAY(format => 'ALL'));