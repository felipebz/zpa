-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/CREATE-MACRO.html
SELECT greet() AS greeting FROM DUAL;
SELECT greet(person_name => 'Bob') AS greeting FROM DUAL;