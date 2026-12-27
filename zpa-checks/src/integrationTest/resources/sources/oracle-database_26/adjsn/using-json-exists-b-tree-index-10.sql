-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/using-json-exists-b-tree-index.html
SELECT data
FROM bookings
WHERE JSON_EXISTS(data,
  '$?(@.reservations[*].confirmationNumber.string()
       in ("FGU89A", "FGU89B", "FGU89C"))');