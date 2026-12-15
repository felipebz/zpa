create or replace procedure read_orders(p_id number, l_table varchar2, l_cursor in out sys_refcursor) is
  type order_rows is table of order_log%rowtype;
  l_row order_log%rowtype;
  l_rows order_rows;
  l_code varchar2(10);
  l_one varchar2(10);
  l_held varchar2(100) := 'select * from order_log where id = :1';
  l_row_only varchar2(100) := 'select * from order_log where id = :1';
  l_code_only varchar2(100) := 'select * from order_log where id = :1'; -- Noncompliant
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
  -- A text held in a variable is judged by each statement that runs it: one of them may fetch a whole row.
  execute immediate l_held into l_row using p_id;
  execute immediate l_held into l_code, l_one using p_id;
  execute immediate l_row_only into l_row using p_id;
  execute immediate l_code_only into l_code using p_id;
end;
/
