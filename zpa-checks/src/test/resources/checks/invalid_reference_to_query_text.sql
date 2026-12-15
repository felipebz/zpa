declare
  rg recordgroup;
  n number;
  l_query varchar2(200) := 'select code from depot where region_id = :orders.depot_id'; -- Noncompliant {{The block "orders" has no item "depot_id": the host variable ":orders.depot_id" names an item that does not exist.}}
  l_filter varchar2(200);
  col varchar2(30) := 'code';
  procedure load_from(p_query varchar2) is
  begin
    rg := create_group_from_query('RG_PARAM', p_query);
  end;
begin
  rg := create_group_from_query('RG_A', 'select code from depot where region_id = :orders.region_id');
  rg := create_group_from_query('RG_B', 'select code from depot where region_id = :orders.nope'); -- Noncompliant
  rg := create_group_from_query('RG_C', 'select code from depot where slot = :shelves.slot'); -- Noncompliant {{The form has no block "shelves": the host variable ":shelves.slot" names a block that does not exist.}}
  rg := create_group_from_query('RG_D', 'select code from depot where code = :Orders.Code');

  n := populate_group_with_query(rg, 'select code from depot where region_id = :orders.region_id');
  n := populate_group_with_query(rg, 'select code from depot where region_id = :orders.nope'); -- Noncompliant
  n := populate_group_with_query(rg, 'select code from depot where slot = :shelves.slot'); -- Noncompliant
  n := populate_group_with_query(rg, 'select code from depot where code = :ORDERS.code');

  set_block_property('LINES', default_where, 'where order_id = :orders.code and depot_id = :orders.depot_id'); -- Noncompliant
  set_block_property('LINES', DEFAULT_WHERE, 'order_id = :orders.code and depot_id = :orders.depot_id'); -- Noncompliant
  set_block_property('LINES', default_where, 'WHERE owner = ''SYS'' and depot_id = :orders.region_id');
  set_block_property('LINES', onetime_where, 'depot_id = :orders.depot_id'); -- Noncompliant
  set_block_property('LINES', order_by, 'depot_id = :orders.depot_id');

  rg := create_group_from_query('RG_E', 'select code from depot where region_id = ' || l_filter || ' and kind = :orders.kind'); -- Noncompliant
  rg := create_group_from_query('RG_F', 'select code from depot where region_id = ' || :orders.region_id);
  rg := create_group_from_query('RG_G', 'select code from depot where code = :orders.' || col);

  load_from('select code from depot where code = :orders.nope');
  rg := create_group_from_query('RG_H', l_query);

  rg := create_group_from_query('RG_I', 'select code from depot where a = :global.user_id and b = :system.current_item and c = :x');

  execute immediate 'select code from depot where code = :orders.nope';
end;
