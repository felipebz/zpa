-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/SELECT.html
WITH dept_totals AS (
  WITH earn_gt_dept_first_2_hires AS (
    SELECT * FROM hr.employees all_emp
    WHERE salary > (
      WITH first_two_dept_hires AS (
        SELECT * FROM hr.employees first_2
        WHERE first_2.department_id = all_emp.department_id -- correlated
        ORDER BY hire_date FETCH FIRST 2 ROWS ONLY
      )
      SELECT AVG ( salary )
      FROM first_two_dept_hires
    )
  )
  SELECT department_id, SUM ( salary ) total_sal
  FROM earn_gt_dept_first_2_hires
  GROUP BY ALL
)
SELECT MIN ( total_sal ), MAX ( total_sal )
FROM dept_totals;