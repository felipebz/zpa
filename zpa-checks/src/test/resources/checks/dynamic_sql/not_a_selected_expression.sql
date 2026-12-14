create or replace procedure list_codes(l_cursor in out sys_refcursor, l_cols varchar2) is
begin
  open l_cursor for 'select distinct code from order_line order by price'; -- Noncompliant
  open l_cursor for 'select distinct code from order_line order by code';
  open l_cursor for 'select distinct ' || l_cols || ' from order_line order by price';
end;
/
