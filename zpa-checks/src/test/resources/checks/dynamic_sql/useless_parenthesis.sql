create or replace procedure list_codes(l_cursor in out sys_refcursor, l_list varchar2) is
begin
  open l_cursor for 'select code from order_line where kind = ((1))'; -- Noncompliant
  open l_cursor for 'select code from order_line where kind = (1)';
  -- The hole may be a list, which the inner parentheses delimit.
  open l_cursor for 'select code from order_line where (kind, 1) in ((' || l_list || '))';
end;
/
