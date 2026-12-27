-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/ALTER-VIEW.html
CREATE VIEW devsimple_ev1 (EID, ENAME, AGE, SALARY) AS SELECT * FROM employee;
ALTER VIEW devsimple_ev1 MODIFY
  (EID ANNOTATIONS(Label 'EID'),
   ENAME ANNOTATIONS(Label 'ENAME'),
   AGE ANNOTATIONS(Label 'AGE'),
   SALARY ANNOTATIONS(Label 'SALARY'));