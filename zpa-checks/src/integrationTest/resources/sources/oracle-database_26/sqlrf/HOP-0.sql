-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/HOP.html
SELECT ip, visit_time, window_start, window_end
FROM HOP(
  visit,
  COLUMNS ( visit_time ),
  INTERVAL '5' SECOND,
  INTERVAL '10' SECOND
)
ORDER BY visit_time, window_start;