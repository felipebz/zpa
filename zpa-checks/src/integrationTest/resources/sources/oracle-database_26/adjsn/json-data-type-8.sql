-- https://docs.oracle.com/en/database/oracle/oracle-database/26/adjsn/json-data-type.html
SELECT json_serialize('{"price" : 20, "currency" : "€"}' ASCII ORDERED);