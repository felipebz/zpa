-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/is_uuid.html
SELECT IS_UUID(
         RAW_TO_UUID(UUID(5, 'dns', 'www.example.com')),
         5,
         'dns',
         'www.example.com'
       )
FROM DUAL;