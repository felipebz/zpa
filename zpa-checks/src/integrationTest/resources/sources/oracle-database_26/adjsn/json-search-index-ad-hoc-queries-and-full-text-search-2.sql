-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/json-search-index-ad-hoc-queries-and-full-text-search.html
EXPLAIN PLAN FOR
SELECT data
FROM bookings
WHERE JSON_EXISTS(data, '$.traveler.phone');
SELECT * FROM TABLE(DBMS_XPLAN.DISPLAY(format => 'ALL'));