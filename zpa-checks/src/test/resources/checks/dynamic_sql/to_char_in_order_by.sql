create or replace procedure list_codes(l_cursor in out sys_refcursor, l_cols varchar2) is
begin
  open l_cursor for 'select code from order_line order by to_char(created_on)'; -- Noncompliant
  open l_cursor for 'select to_char(created_on), code from order_line order by 1'; -- Noncompliant
  open l_cursor for 'select code from order_line order by created_on';
  -- The hole may write several columns: the position may name another one.
  open l_cursor for 'select ' || l_cols || ', to_char(created_on) from order_line order by 2';
end;
/
