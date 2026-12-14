create or replace procedure purge_orders is
begin
  execute immediate 'delete from order_log where status = 1 and kind = 2 or kind = 3'; -- Noncompliant
  execute immediate 'delete from order_log where status = 1 and (kind = 2 or kind = 3)';
end;
/
