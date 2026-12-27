-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/CUMULATE.html
SELECT ip, visit_time, window_start, window_end
FROM CUMULATE(
  visit,
  COLUMNS ( visit_time ),
  INTERVAL '5' SECOND,
  INTERVAL '15' SECOND
);