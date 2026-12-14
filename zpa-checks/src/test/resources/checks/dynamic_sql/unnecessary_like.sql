create or replace procedure list_codes(l_cursor in out sys_refcursor, l_pattern varchar2) is
begin
  open l_cursor for 'select code from order_line where note like ''abc'''; -- Noncompliant
  open l_cursor for 'select code from order_line where note like ''abc%''';
  -- The pattern is not known.
  open l_cursor for 'select code from order_line where note like ''' || l_pattern || '''';
end;
/
