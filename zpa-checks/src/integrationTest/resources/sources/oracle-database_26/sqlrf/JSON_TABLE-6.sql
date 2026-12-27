-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/JSON_TABLE.html
SELECT t.*
FROM j_purchaseorder
NESTED po_document COLUMNS(PONumber, Reference,
NESTED LineItems[*] COLUMNS(ItemNumber, Quantity)
) t;