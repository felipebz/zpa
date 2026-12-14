create or replace procedure purge_orders is
begin
  execute immediate 'delete from order_log where status = status'; -- Noncompliant
  execute immediate 'delete from order_log where status = kind';
end;
/
