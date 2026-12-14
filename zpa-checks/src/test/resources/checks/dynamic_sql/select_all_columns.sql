create or replace procedure read_orders(p_id number, l_table varchar2, l_cursor in out sys_refcursor) is
  type order_rows is table of order_log%rowtype;
  l_row order_log%rowtype;
  l_rows order_rows;
  l_code varchar2(10);
begin
  -- The hole is a whole table name: the `*` is reported, as in the static statement below.
  open l_cursor for 'select * from ' || l_table; -- Noncompliant
--                          ^
  open l_cursor for select * from order_log; -- Noncompliant
  -- The rows go to a whole row, as in a static SELECT … INTO.
  execute immediate 'select * from order_log where id = :1' into l_row using p_id;
  execute immediate 'select * from order_log' bulk collect into l_rows;
  execute immediate 'select * from order_log where id = :1' into l_code using p_id; -- Noncompliant
  -- The rows of an inner query go to no target.
  execute immediate 'select * from (select * from order_log) where id = :1' into l_row using p_id; -- Noncompliant
end;
/
