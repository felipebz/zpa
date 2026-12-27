-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/is-json-condition.html
SELECT COUNT(1) FROM jsontab1 WHERE j IS JSON
VALIDATE
         '{"type" : "object",
              "properties" : {
                  "id" : {
                      "type" : "number"
                   }
               }
           }';