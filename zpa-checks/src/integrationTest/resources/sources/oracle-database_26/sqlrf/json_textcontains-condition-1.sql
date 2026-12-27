-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/json_textcontains-condition.html
CREATE INDEX ix
  ON families(family_doc)
  INDEXTYPE IS CTXSYS.CONTEXT
  PARAMETERS ('SECTION GROUP CTXSYS.JSON_SECTION_GROUP SYNC (ON COMMIT)');