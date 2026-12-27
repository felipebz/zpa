-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/json-search-index-ad-hoc-queries-and-full-text-search.html
SELECT data
FROM bookings
WHERE json_value(data, '$.traveler.email') = 'jane.doe@example.com';