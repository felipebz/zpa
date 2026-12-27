-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/TUMBLE.html
SELECT window_start, window_end, COUNT(*)
FROM TUMBLE(
  visit,
  COLUMNS ( visit_time ),
  INTERVAL '10' SECOND
)
GROUP BY window_start, window_end
ORDER BY window_start, window_end;