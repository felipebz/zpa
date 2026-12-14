create or replace procedure purge_orders is
begin
  execute immediate 'delete from order_log where status in (1, 2, 1)'; -- Noncompliant
  execute immediate 'delete from order_log where status in (1, 2, 3)';
end;
/
