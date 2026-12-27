-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/retail_day_exists.html
SELECT
RETAIL_MONTH(order_date, 'DEFAULT', 'RESTATED') month,
SUM(sales) sales
FROM fact
WHERE RETAIL_DAY_EXISTS(order_date, 'RESTATED') = TRUE
GROUP BY ALL
ORDER BY 1;