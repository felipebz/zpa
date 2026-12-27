-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/using-json-exists-b-tree-index.html
SELECT data
FROM bookings
WHERE JSON_EXISTS(data,
  '$.traveler?(@.email.string() == $var1)'
  PASSING 'jane.doe@example.com' AS "var1");