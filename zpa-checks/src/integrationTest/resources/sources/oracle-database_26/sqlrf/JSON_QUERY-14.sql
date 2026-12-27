-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/JSON_QUERY.html
SELECT JSON_QUERY('{a:100, b:200, c:300}', '$.a' DISALLOW SCALARS ERROR ON ERROR)  AS value
  FROM DUAL;