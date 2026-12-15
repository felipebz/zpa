create or replace procedure purge_held(p_days number) is
  l_default varchar2(200) := 'delete from order_log where status = null'; -- Noncompliant {{Fix this comparison or change to "IS NULL".}}
--                                                        ^^^^^^^^^^^^^
  l_assigned varchar2(200);
  l_shared varchar2(200) := 'delete from order_note where kind = null'; -- Noncompliant
  l_twice varchar2(200);
  l_fetched varchar2(200) := 'delete from order_log where flag = null';
  l_grown varchar2(200);
  l_kept varchar2(200) := 'delete from order_log where status is null';
begin
  l_assigned := 'delete from order_log where note = null'; -- Noncompliant
  execute immediate l_default;
  execute immediate l_assigned;
  execute immediate l_kept;
  -- Run by two statements: the text is walked once, and its issue reported once.
  execute immediate l_shared;
  execute immediate l_shared;
  -- Two assignments: the variable is not followed.
  l_twice := 'delete from order_log where code = null';
  l_twice := 'delete from order_log where kind = null';
  execute immediate l_twice;
  -- Written by an INTO: the variable is not followed.
  select max(text) into l_fetched from order_text;
  execute immediate l_fetched;
  -- An assignment that reads the variable: it is not followed.
  l_grown := l_grown || 'delete from order_log where code = null';
  execute immediate l_grown;
end;
/
