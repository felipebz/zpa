create table order_code (code varchar2(10), amount number);

create or replace procedure purge_codes is
begin
  execute immediate 'delete from order_code where code = 10'; -- Noncompliant
  execute immediate 'delete from order_code where code = ''10''';
end;
/
