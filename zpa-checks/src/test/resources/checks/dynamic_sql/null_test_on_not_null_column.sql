create table order_tag (code number not null, note varchar2(10));

create or replace procedure count_tags(l_join varchar2) is
  n number;
begin
  execute immediate 'select count(*) from order_tag where code is null' into n; -- Noncompliant
  execute immediate 'select count(*) from order_tag where note is null' into n;
  -- The hole may join a source whose own column takes the name.
  execute immediate 'select count(*) from order_tag ' || l_join || ' where code is null' into n;
end;
/
