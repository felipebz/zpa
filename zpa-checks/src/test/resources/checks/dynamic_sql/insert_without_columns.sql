create or replace procedure copy_orders(p_target varchar2, p_id number) is
  l_cols varchar2(100) := '(a, b)';
begin
  execute immediate 'insert into order_copy values (1, 2)'; -- Noncompliant
  execute immediate 'insert into order_copy (a, b) values (1, 2)';
  -- The hole parses as an alias, but it may be the column list.
  execute immediate 'insert into order_copy ' || l_cols || ' values (1, 2)';
  -- The hole is the target, and it may hold the column list too.
  execute immediate 'insert into ' || p_target || ' select * from staged_orders';
  -- A hole among the values does not write the column list.
  execute immediate 'insert into order_copy values (' || p_id || ', 2)'; -- Noncompliant
end;
/
