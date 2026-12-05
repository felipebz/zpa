select code
  from depot
 where region_id = :parameter.p_region
   and kind = :parameter.p_kind -- Noncompliant {{The form has no parameter "p_kind": the host variable ":parameter.p_kind" names a parameter that does not exist.}}
