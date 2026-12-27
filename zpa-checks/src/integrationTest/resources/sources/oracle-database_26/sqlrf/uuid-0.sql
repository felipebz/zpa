-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/uuid.html
SELECT RAW_TO_UUID(UUID(5, 'dns', 'www.example.com')) FROM DUAL;