create or replace procedure count_crates(l_filter varchar2) is
  n number;
begin
  execute immediate 'select count(*) from shelf s left join crate c on c.shelf_id = s.id where c.color = ''RED''' into n; -- Noncompliant
  execute immediate 'select count(*) from shelf s left join crate c on c.shelf_id = s.id and c.color = ''RED''' into n;
  execute immediate 'select count(*) from shelf s left join crate c on c.shelf_id = s.id where ' || l_filter || ' and c.color = ''RED''' into n;
end;
/
