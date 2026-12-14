create or replace procedure list_lines(l_cursor in out sys_refcursor) is
begin
  open l_cursor for 'select code from order_line l, order_head h where l.head_id = h.id'; -- Noncompliant
  open l_cursor for 'select l.code from order_line l, order_head h where l.head_id = h.id';
end;
/
