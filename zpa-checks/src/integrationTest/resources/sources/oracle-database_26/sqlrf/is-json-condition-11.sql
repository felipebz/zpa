-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/is-json-condition.html
ALTER TABLE jsontab1
ADD jschd JSON CONSTRAINT jschdsv
                   CHECK (jschd IS JSON VALIDATE USING '{"type":"string"}');