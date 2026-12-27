-- https://docs.oracle.com/en/database/oracle/oracle-database/26/sqlrf/SELECT.html
SELECT oi.unit_price*oi.quantity line_val, o.order_id, o.order_status, p.product_name, c.cust_email
FROM oe.Order_Items oi JOIN TO ONE
             (oe.Orders o, oe.Product_Information p, oe.Customers c)
ORDER BY o.order_id, oi.line_item_id;