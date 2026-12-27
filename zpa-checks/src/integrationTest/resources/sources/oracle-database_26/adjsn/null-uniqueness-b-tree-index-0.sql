-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/null-uniqueness-b-tree-index.html
CREATE INDEX email_idx_with_nulls ON bookings b
  (json_value(data, '$.traveler.email.string()'
     ERROR ON ERROR NULL ON EMPTY), 1);