-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/dateadd.html
SELECT DATEADD(
  HOUR,
  1,
  TO_TIMESTAMP_TZ(
     '09-MAR-2025 01:59:59 AMERICA/LOS_ANGELES PST',
     'DD-MON-YYYY HH24:MI:SS TZR TZD'
    )
 );