-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/time_bucket-datetime.html
SELECT TIME_BUCKET ( DATE '2005-03-10', 'P1Y', DATE '2004-02-29' ON OVERFLOW ERROR );