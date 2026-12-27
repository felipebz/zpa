-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/json_transform-right-hand-side-rhs-path-expressions.html
SELECT
          json_transform('{"a":1,"b":2}',
                    SET '$.c' = PATH 'decode($.a, 3, "cat", 2,
          "dog", "horse")')  FROM DUAL;