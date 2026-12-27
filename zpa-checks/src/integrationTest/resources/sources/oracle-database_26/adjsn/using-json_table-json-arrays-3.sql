-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/using-json_table-json-arrays.html
SELECT jt.*
  FROM j_purchaseorder po,
       json_table(po.data
         COLUMNS (Requestor,
                  NESTED ShippingInstructions.Phone[*]
                    COLUMNS (type, "number"))) AS "JT";