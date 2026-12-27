-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/TUMBLE.html
SELECT ip, visit_time, window_start, window_end
FROM TUMBLE(
  visit,
  COLUMNS ( visit_time ),
  INTERVAL '10' SECOND,
  INTERVAL '5' SECOND
)
ORDER BY visit_time;