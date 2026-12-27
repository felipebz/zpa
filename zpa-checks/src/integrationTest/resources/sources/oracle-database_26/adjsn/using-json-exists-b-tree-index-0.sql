-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/using-json-exists-b-tree-index.html
DROP INDEX confirmationNo_idx;
CREATE MULTIVALUE INDEX confirmationNo_idx ON bookings b
  (b.data.reservations[*].confirmationNumber.string());