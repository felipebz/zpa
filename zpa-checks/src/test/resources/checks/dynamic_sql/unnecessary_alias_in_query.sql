create or replace procedure list_codes(l_cursor in out sys_refcursor, l_join varchar2) is
begin
  open l_cursor for 'select l.code from order_line l'; -- Noncompliant
  open l_cursor for 'select code from order_line';
  -- The hole may join another source of the same name.
  open l_cursor for 'select l.code from order_line l ' || l_join;
end;
/
