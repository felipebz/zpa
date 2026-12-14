create or replace procedure list_codes(l_cursor in out sys_refcursor) is
begin
  open l_cursor for 'select nvl(code, null) from order_line'; -- Noncompliant
  open l_cursor for 'select nvl(code, ''x'') from order_line';
end;
/
