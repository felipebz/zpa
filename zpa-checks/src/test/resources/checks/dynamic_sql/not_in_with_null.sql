create or replace procedure purge_orders is
begin
  execute immediate 'delete from order_log where status not in (1, null)'; -- Noncompliant
  execute immediate 'delete from order_log where status <> all (1, null)'; -- Noncompliant
  execute immediate 'delete from order_log where status not in (1, 2)';
end;
/
