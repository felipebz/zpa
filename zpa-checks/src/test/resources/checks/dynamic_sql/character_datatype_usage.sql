create or replace procedure build_tables is
begin
  execute immediate 'create table order_note (code char(10))'; -- Noncompliant
  execute immediate 'create table order_memo (code varchar2(10))';
end;
/
