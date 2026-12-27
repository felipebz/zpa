-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/json_textcontains-condition.html
SELECT family_doc FROM families
  where json_textcontains(family_doc, '$.family.id', '10');