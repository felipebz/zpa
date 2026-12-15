declare
  rg recordgroup;
  l_filter varchar2(200);
begin
  rg := create_group_from_query('RG_A', 'select code from depot where owner = ''SYS'' and kind = :orders.kind'); -- Noncompliant [[sc=98;ec=110]]
  rg := create_group_from_query('RG_B', q'[select code from depot where note = 'x' and kind = :orders.kind]'); -- Noncompliant [[sc=95;ec=107]]
  rg := create_group_from_query('RG_C', 'select code from depot
 where kind = :orders.kind'); -- Noncompliant [[sc=15;ec=27]]
  -- Noncompliant@+1 [[sc=78;el=+1;ec=5]]
  rg := create_group_from_query('RG_D', 'select code from depot where kind = :orders.
kind');
  rg := create_group_from_query('RG_E', 'select code from depot where a = ' || l_filter || ' and kind = :orders.kind'); -- Noncompliant [[sc=105;ec=117]]
  set_block_property('LINES', default_where, 'note = ''x'' and kind = :orders.kind'); -- Noncompliant [[sc=71;ec=83]]
end;
