-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/is-json-condition.html
SELECT col1
  FROM t
  WHERE col1 IS NOT JSON STRICT AND col1 IS JSON LAX;