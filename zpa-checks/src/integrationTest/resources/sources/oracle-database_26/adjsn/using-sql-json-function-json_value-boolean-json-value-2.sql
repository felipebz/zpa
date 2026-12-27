-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/using-sql-json-function-json_value-boolean-json-value.html
DECLARE
  b     BOOLEAN;
  jdata CLOB;
BEGIN
  SELECT data INTO jdata FROM j_purchaseorder
    WHERE rownum = 1;
  b := json_value(jdata, '$.AllowPartialShipment'
                  RETURNING BOOLEAN
                  ERROR ON ERROR);
END;
/