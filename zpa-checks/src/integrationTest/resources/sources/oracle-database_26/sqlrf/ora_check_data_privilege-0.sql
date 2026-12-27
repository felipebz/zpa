-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/ora_check_data_privilege.html
SELECT name, manager,
    ORA_CHECK_DATA_PRIVILEGE (emp, 'SELECT') AS list,
    ORA_CHECK_DATA_PRIVILEGE (emp, 'UPDATE', phone)
                                  AS update_phone
FROM hr.employees emp;