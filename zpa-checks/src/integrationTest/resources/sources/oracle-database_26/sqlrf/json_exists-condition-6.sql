-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/json_exists-condition.html
SELECT name FROM t

  WHERE JSON_EXISTS(name, '$[1]?(@.middle == $var1)' PASSING 'Anne' as "var1");