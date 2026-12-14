create or replace procedure list_dates(l_cursor in out sys_refcursor, l_args varchar2) is
begin
  open l_cursor for 'select to_date(code) from order_line'; -- Noncompliant
  open l_cursor for 'select to_date(code, ''yyyy-mm-dd'') from order_line';
  -- The hole may write the format too.
  open l_cursor for 'select to_date(' || l_args || ') from order_line';
end;
/
