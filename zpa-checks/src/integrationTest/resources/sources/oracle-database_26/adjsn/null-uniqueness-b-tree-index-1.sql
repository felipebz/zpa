-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/null-uniqueness-b-tree-index.html
DROP INDEX confirmationNo_idx;
CREATE UNIQUE MULTIVALUE INDEX confirmationNo_idx ON bookings b
  (b.data.reservations[*].confirmationNumber.string());