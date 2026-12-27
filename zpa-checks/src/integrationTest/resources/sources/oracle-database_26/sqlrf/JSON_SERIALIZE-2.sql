-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/JSON_SERIALIZE.html
SELECT
  JSON_SERIALIZE ( '{
     "xArray": [], "cArray": [], "_id" : {}, "_currency" : "â‚¬",
     "bObject": {}, "yObject" : {}, "zScalar": 1, "aScalar": 2
    }'
    ASCII PRETTY ORDERED
  ) ASCII_PRETTY_ORDERED_JSON;