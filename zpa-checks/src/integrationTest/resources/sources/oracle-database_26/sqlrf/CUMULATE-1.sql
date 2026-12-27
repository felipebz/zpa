-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/CUMULATE.html
SELECT window_start, window_end, COUNT(*)
FROM CUMULATE(
  visit,
  COLUMNS ( visit_time ),
  INTERVAL '5' SECOND,
  INTERVAL '15' SECOND
)
GROUP BY window_start, window_end
ORDER BY window_start, window_end;