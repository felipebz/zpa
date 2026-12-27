-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/is-json-condition.html
CREATE TABLE tab (jcol JSON CONSTRAINT jchk
  CHECK (jcol IS JSON VALIDATE '{"type" : "object"}'));