select code
  from depot
 where region_id = :global.region
   and code = :system.current_item
   and kind = :kind;

create or replace trigger depot_biu
  before insert or update on depot
  referencing new as n
  for each row
begin
  :new.code := upper(:old.code);
  :n.name := :parent.name;
end;
/
