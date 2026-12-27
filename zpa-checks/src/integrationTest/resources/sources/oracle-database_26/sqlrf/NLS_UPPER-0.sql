-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/NLS_UPPER.html
SELECT NLS_UPPER('groÃŸe') "Uppercase"
  FROM DUAL;
SELECT NLS_UPPER('groÃŸe', 'NLS_SORT = XGerman') "Uppercase"
  FROM DUAL;