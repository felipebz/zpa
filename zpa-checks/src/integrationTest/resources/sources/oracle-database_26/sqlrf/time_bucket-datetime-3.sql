-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/time_bucket-datetime.html
SELECT TIME_BUCKET ( DATE '-2022-06-29', 'P5M', DATE '-2022-01-01', END );