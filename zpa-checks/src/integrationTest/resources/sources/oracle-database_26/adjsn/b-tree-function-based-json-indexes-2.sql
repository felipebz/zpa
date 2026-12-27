-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/b-tree-function-based-json-indexes.html
CREATE INDEX email_idx ON bookings b
  (json_value(data, '$.traveler.email.string()'
     ERROR ON ERROR NULL ON EMPTY));