-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/composite-b-tree-index.html
CREATE INDEX name_idx ON bookings
  (json_value(data, '$.traveler.last' ERROR ON ERROR NULL ON EMPTY),
   json_value(data, '$.traveler.first' ERROR ON ERROR NULL ON EMPTY));