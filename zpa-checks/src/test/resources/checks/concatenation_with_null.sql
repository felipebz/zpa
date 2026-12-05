begin
  var := 'a'||null; -- Noncompliant {{Review this concatenation with NULL value.}}
--            ^^^^

  var := 'a'||''; -- Noncompliant
--            ^^

  var := 'a'||'1';
  var := 'a'||1 + null;
  var := 'a'||null + 1; -- Noncompliant
end;