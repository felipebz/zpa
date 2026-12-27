-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/b-tree-multi-value-function-based-json-indexes.html
CREATE MULTIVALUE INDEX confirmationNo_idx ON bookings b
  (b.data.reservations[*].confirmationNumber.string());