-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/MERGE.html
MERGE INTO employees target USING employees_updates source
 ON(target.employee_id = source.employee_id )
 WHEN MATCHED THEN
   UPDATE SET
     target.first_name=source.first_name,
     target.last_name=source.last_name,
     target.salary=source.salary
WHEN NOT MATCHED THEN
  INSERT (employee_id, first_name, last_name, salary)
  VALUES ( source.employee_id, source.first_name, source.last_name, source_salary);