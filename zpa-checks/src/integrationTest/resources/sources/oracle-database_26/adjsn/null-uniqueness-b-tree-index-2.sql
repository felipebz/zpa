-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/null-uniqueness-b-tree-index.html
DROP INDEX email_idx;
CREATE UNIQUE INDEX email_idx ON bookings b
  (json_value(data, '$.traveler.email.string()'
     ERROR ON ERROR NULL ON EMPTY));