-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/json_textcontains-condition.html
SELECT family_doc FROM families
  WHERE JSON_TEXTCONTAINS(family_doc, '$.family.address.apt', '10');