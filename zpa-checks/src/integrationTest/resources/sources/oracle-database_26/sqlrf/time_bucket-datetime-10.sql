-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/time_bucket-datetime.html
SELECT TIME_BUCKET ( DATE '2004-04-02', 'P1Y', DATE '2003-02-28' LAST DAY OF MONTH );