create procedure run_check(p_id number) is
  v_code  varchar2(5);
  v_tag   crate.code%type;
  v_short bin.short_code%type;
  v_qty   number(3);
  cursor c_crates is select code from crate;
begin
  select code into v_code from crate where id = p_id; -- Noncompliant {{Column "CODE" holds up to 10 characters, but "V_CODE" holds 5: a longer value raises ORA-06502.}}
  select code into v_tag from crate where id = p_id;
  select code into v_short from crate where id = p_id; -- Noncompliant
  select qty into v_qty from crate where id = p_id; -- Noncompliant {{Column "QTY" holds up to 6 digits before the point, but "V_QTY" holds 3: a larger value raises ORA-06502.}}
  open c_crates;
  fetch c_crates into v_code; -- Noncompliant
  close c_crates;
  update crate set qty = 0 where id = p_id returning code into v_code; -- Noncompliant
end;
/
create procedure run_kinds(p_id number) is
  v_pad   varchar2(5);
  v_wide  varchar2(5 byte);
  v_wchar varchar2(5 char);
  v_name  nvarchar2(5);
  v_hash  raw(8);
  v_price number(5, 1);
  v_cents number(7, 1);
  v_one   char;
  v_big   varchar2(20);
  v_int   integer;
  v_star  number(*, 2);
  v_num   number;
  v_text  clob;
  v_cnt   pls_integer;
  v_row   crate%rowtype;
  v_mb    varchar2(10 byte);
begin
  select pad into v_pad from crate where id = p_id; -- Noncompliant
  select wide into v_wide from crate where id = p_id;
  select wide into v_wchar from crate where id = p_id;
  select name into v_name from crate where id = p_id; -- Noncompliant
  select hash into v_hash from crate where id = p_id; -- Noncompliant {{Column "HASH" holds up to 16 bytes, but "V_HASH" holds 8: a longer value raises ORA-06502.}}
  select price into v_price from crate where id = p_id; -- Noncompliant
  -- A smaller scale only rounds.
  select price into v_cents from crate where id = p_id;
  select code into v_one from crate where id = p_id; -- Noncompliant
  -- The same size or larger, and sizes that are not known.
  select code into v_big from crate where id = p_id;
  select qty, price into v_int, v_star from crate where id = p_id;
  select qty, code, code into v_num, v_text, v_cnt from crate where id = p_id;
  select * into v_row from crate where id = p_id;
  select loose into v_qty_nowhere from crate where id = p_id;
  select upper(code), substr(code, 1, 5) into v_pad, v_pad from crate where id = p_id;
  -- Bytes against characters of the same number: not decided.
  select wide2 into v_mb from crate where id = p_id;
  -- A conversion, not a size.
  select code into v_star from crate where id = p_id;
  select qty into v_pad from crate where id = p_id;
end;
/
create package pk_shape as
  subtype t_short is varchar2(5);
  subtype t_long is varchar2(10);
  subtype t_text is varchar2;
end;
/
create package body pk_shape as
  procedure run_targets(p_id number) is
    type t_codes is table of varchar2(5);
    type t_wide_codes is table of varchar2(10);
    type t_row is record (code varchar2(5), qty number(6));
    type t_wide_row is record (code varchar2(10), qty number(6));
    type t_rows is table of t_row;
    type t_wide_rows is table of t_wide_row;
    subtype t_tiny is varchar2(3);
    v_codes      t_codes;
    v_wide_codes t_wide_codes;
    v_rows       t_rows;
    v_wide_rows  t_wide_rows;
    r            t_row;
    r_wide       t_wide_row;
    v_short      t_short;
    v_long       t_long;
    v_tiny       t_tiny;
    v_text       t_text;
  begin
    -- BULK COLLECT into a collection of a smaller element, or of records with a smaller field.
    select code bulk collect into v_codes from crate; -- Noncompliant {{Column "CODE" holds up to 10 characters, but "V_CODES" holds 5: a longer value raises ORA-06502.}}
    select code, qty bulk collect into v_rows from crate; -- Noncompliant {{Column "CODE" holds up to 10 characters, but "V_ROWS.CODE" holds 5: a longer value raises ORA-06502.}}
    select code bulk collect into v_wide_codes from crate;
    select code, qty bulk collect into v_wide_rows from crate;
    -- A record field, or a whole record, as the target.
    select code into r.code from crate where id = p_id; -- Noncompliant {{Column "CODE" holds up to 10 characters, but "R.CODE" holds 5: a longer value raises ORA-06502.}}
    select code, qty into r from crate where id = p_id; -- Noncompliant
    select code into r_wide.code from crate where id = p_id;
    select code, qty into r_wide from crate where id = p_id;
    -- A subtype of the package or of the unit.
    select code into v_short from crate where id = p_id; -- Noncompliant
    select code into v_tiny from crate where id = p_id; -- Noncompliant
    select code into v_long from crate where id = p_id;
    select code into v_text from crate where id = p_id;
  end;
end;
/
