-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/verifying-index-usage.html
EXPLAIN PLAN FOR
SELECT data
FROM bookings
WHERE JSON_VALUE(data, '$.traveler.emailAddress') = 'jane.doe@example.com';