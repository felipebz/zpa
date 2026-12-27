-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/retail_day_exists.html
SELECT
CASE
WHEN RETAIL_DAY_EXISTS(order_date, 'RESTATED') = TRUE
THEN RETAIL_MONTH(order_date, 'DEFAULT', 'RESTATED')
ELSE '#INVALID_DAY#'
END month,
SUM(sales) sales
FROM fact
GROUP BY ALL
ORDER BY 1;