-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/time_bucket-datetime.html
SELECT TIME_BUCKET (DATE '2022-06-29', INTERVAL '5' YEAR, DATE '2000-01-01', START);