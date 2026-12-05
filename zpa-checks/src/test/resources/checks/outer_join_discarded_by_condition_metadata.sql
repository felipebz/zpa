create procedure run_unqualified is
  n number;
begin
  -- Only the metadata tells that COLOR is a column of CRATE.
  select count(*) into n from shelf s left join crate c on c.shelf_id = s.id where color = 'RED'; -- Noncompliant
  -- A repeated alias: in the ON of the inner join, LABEL lacks COLOR, so Oracle reads the outer-joined CRATE.
  select count(*) into n from shelf s left join crate c on c.shelf_id = s.id join label c on c.color = 'RED'; -- Noncompliant
  select count(*) into n from shelf s left join crate c on c.shelf_id = s.id join label c on c.id = s.id;
end;
/
