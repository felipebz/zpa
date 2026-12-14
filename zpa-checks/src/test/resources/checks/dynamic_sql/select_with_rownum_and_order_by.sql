create or replace procedure list_codes(l_cursor in out sys_refcursor) is
begin
  open l_cursor for 'select code from order_line where rownum <= 5 order by code'; -- Noncompliant
  open l_cursor for 'select * from (select code from order_line order by code) where rownum <= 5';
end;
/
