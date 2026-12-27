-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/is_uuid.html
SELECT IS_UUID(
         '{e24e8de0-d663-428f-baaa-1be5f019cd25}',
         4
       )
FROM DUAL;