-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/function-based-vector-indexes.html
EXPLAIN PLAN FOR
SELECT JSON_VALUE(data, '$.traveler.first') AS traveler
FROM bookings
ORDER BY VECTOR_DISTANCE(
  JSON_VALUE(data, '$.notes_embedding' RETURNING VECTOR(8, FLOAT32)),
  TO_VECTOR('[0.12,-1.98,3.14,-2.71,0.57,-0.69,1.41,-0.30]')
)
FETCH APPROX FIRST 2 ROWS ONLY;
SELECT * FROM TABLE(DBMS_XPLAN.DISPLAY(format => 'ALL'));