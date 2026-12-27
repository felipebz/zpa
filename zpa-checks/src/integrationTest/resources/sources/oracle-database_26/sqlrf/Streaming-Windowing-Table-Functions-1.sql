-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/Streaming-Windowing-Table-Functions.html
SELECT *
FROM TUMBLE (sales, COLUMNS (event_time), INTERVAL '1' HOUR);