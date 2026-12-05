select code, name
  from depot
 where region_id = :orders.region_id
   and code = :ORDERS.Code
   and label = :"orders".code
   and note = :"orders".nope -- Noncompliant {{The block "orders" has no item "nope": the host variable ":"orders".nope" names an item that does not exist.}}
   and kind = :orders.depot_kind -- Noncompliant {{The block "orders" has no item "depot_kind": the host variable ":orders.depot_kind" names an item that does not exist.}}
   and slot = :shelves.slot -- Noncompliant {{The form has no block "shelves": the host variable ":shelves.slot" names a block that does not exist.}}
