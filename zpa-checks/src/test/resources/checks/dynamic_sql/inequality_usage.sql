create or replace procedure purge_orders is
begin
  execute immediate 'delete from order_log where status != 1'; -- Noncompliant
  execute immediate 'delete from order_log where status <> 1';
end;
/
