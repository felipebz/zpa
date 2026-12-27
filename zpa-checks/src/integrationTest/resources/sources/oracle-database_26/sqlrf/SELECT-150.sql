-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/SELECT.html
SELECT oi.unit_price*oi.quantity line_val, o.order_id, o.order_status, p.product_name, c.cust_email
FROM oe.Order_Items oi JOIN TO ONE
(LEFT OUTER JOIN oe.Orders o ON oi.order_id=o.order_id
LEFT OUTER JOIN oe.Product_Information p ON oi.product_id=p.product_id
LEFT OUTER JOIN oe.Customers c ON o.customer_id=c.customer_id)
ORDER BY o.order_id, oi.line_item_id;