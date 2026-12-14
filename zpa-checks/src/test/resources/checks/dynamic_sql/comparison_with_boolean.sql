create or replace procedure toggle_orders is
begin
  execute immediate 'begin if order_api.is_open = true then null; end if; end;'; -- Noncompliant
  execute immediate 'begin if order_api.is_open then null; end if; end;';
end;
/
