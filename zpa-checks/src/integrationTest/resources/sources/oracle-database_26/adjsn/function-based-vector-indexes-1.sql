-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/function-based-vector-indexes.html
SELECT VECTOR_DIMS(JSON_VALUE(data, '$.notes_embedding' RETURNING VECTOR)) AS dimensions,
       VECTOR_DIMENSION_FORMAT(JSON_VALUE(data, '$.notes_embedding' RETURNING VECTOR)) AS element_type
FROM bookings
WHERE JSON_EXISTS(data, '$.notes_embedding');