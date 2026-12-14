create or replace procedure purge_orders(l_filter varchar2, l_suffix varchar2, p_id number, l_note varchar2) is
  l_cursor sys_refcursor;
  l_handle integer := dbms_sql.open_cursor;
begin
  execute immediate 'delete from order_log where status = null'; -- Noncompliant {{Fix this comparison or change to "IS NULL".}}
--                                               ^^^^^^^^^^^^^
  execute immediate 'delete from order_log where status is null';
  open l_cursor for 'select code from order_log where status <> null'; -- Noncompliant
  dbms_sql.parse(l_handle, 'delete from order_log where status = null', dbms_sql.native); -- Noncompliant
  dbms_sql.parse(c => l_handle, statement => 'delete from order_log where status = ''''', language_flag => dbms_sql.native); -- Noncompliant
  -- The comparison with null holds whatever the filter is.
  execute immediate 'delete from order_log where ' || l_filter || ' and status = null'; -- Noncompliant
  -- Holes that write only a value: a number, and a value quoted in the text.
  execute immediate 'delete from order_log where id = ' || p_id || ' and status = null'; -- Noncompliant
  execute immediate 'delete from order_log where note = ''' || l_note || ''' and status = null'; -- Noncompliant
  execute immediate 'delete from order_log where note = ''' || l_note || '''';
  -- With its hole in place the text does not parse: it is not visited.
  execute immediate 'delete from order_log where status = null ' || l_suffix;
  -- A text inside another text is not visited.
  execute immediate 'begin execute immediate ''delete from order_log where status = null''; end;';
  -- A multi-line literal: the issue is on the line that writes the comparison.
  execute immediate 'delete from order_log
                      where kind = 1
                        and status = null'; -- Noncompliant
--                          ^^^^^^^^^^^^^
end;
/
