create sequence order_seq;

create or replace procedure fill_orders is
begin
  execute immediate 'insert into order_log (id) select case when kind = 1 then order_seq.nextval else 0 end from staged_orders'; -- Noncompliant
  execute immediate 'insert into order_log (id) select order_seq.nextval from staged_orders where kind = 1';
end;
/
