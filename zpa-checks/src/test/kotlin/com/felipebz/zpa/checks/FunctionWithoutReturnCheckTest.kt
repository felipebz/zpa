//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.checks

import com.felipebz.zpa.checks.verifier.PlSqlCheckVerifier
import com.felipebz.zpa.checks.verifier.ProjectPlSqlCheckVerifier
import com.felipebz.zpa.checks.verifier.ProjectTestSource
import org.junit.jupiter.api.Test

class FunctionWithoutReturnCheckTest : BaseCheckTest() {

    @Test
    fun procedureReturnsInAnotherFile() = verifyProcedureReturns(false)

    @Test
    fun procedureReturnsInTheSamePackage() = verifyProcedureReturns(true)

    private fun verifyProcedureReturns(local: Boolean) {
        val prefix = if (local) "" else "pk_guard."
        val create = if (local) "" else "create or replace "
        val separator = if (local) "" else "/"
        val functions = """
            ${create}function f_guard(p number, q number) return number is -- Noncompliant
            begin
              if p > 0 then return p; end if;
              ${prefix}ensure(q);
            end;
            $separator
            ${create}function f_loop return number is -- Noncompliant
            begin
              ${prefix}leave_loop;
            end;
            $separator
            ${create}function f_nested return number is
            begin
              ${prefix}reject_value;
            end;
            $separator
            ${create}function f_nested_call return number is -- Noncompliant
            begin
              ${prefix}accept_value;
            end;
            $separator
        """.trimIndent()
        val guards = """
            create or replace package pk_guard as
              procedure ensure(p number);
              procedure leave_loop;
              procedure reject_value;
              procedure accept_value;
            end;
            /
            create or replace package body pk_guard as
              procedure ensure(p number) is
              begin
                if p > 0 then return; end if;
                raise_application_error(-20002, 'not positive');
              end;
              procedure leave_loop is
              begin
                loop return; end loop;
              end;
              procedure reject_value is
                procedure inner_step is begin return; end;
              begin
                inner_step;
                raise program_error;
              end;
              procedure accept_value is
                procedure inner_step is begin return; end;
              begin
                inner_step;
              end;
              ${if (local) functions else ""}
            end;
            /
        """.trimIndent()
        val sources = mutableListOf(ProjectTestSource("guards.sql", guards))
        if (!local) sources += ProjectTestSource("callers.sql", functions)
        ProjectPlSqlCheckVerifier.verify(sources, FunctionWithoutReturnCheck())
    }

    @Test
    fun test() {
        PlSqlCheckVerifier.verify(getPath("function_without_return.sql"), FunctionWithoutReturnCheck())
    }

    @Test
    fun aCallIntoAnotherFileThatAlwaysRaisesEndsItsPath() {
        ProjectPlSqlCheckVerifier.verify(
            listOf(
                ProjectTestSource(
                    "bin_err.sql",
                    """
                    create or replace package bin_err as
                      procedure raise_error(p varchar2);
                    end;
                    /

                    create or replace package body bin_err as
                      procedure raise_error(p varchar2) is
                      begin
                        raise_application_error(-20001, p);
                      end;
                    end;
                    /
                    """.trimIndent()
                ),
                ProjectTestSource(
                    "bin_crate.sql",
                    """
                    create or replace function crate_code(p_id number) return varchar2 is
                      v varchar2(10);
                    begin
                      select code into v from bin_crate where id = p_id;
                      return v;
                    exception
                      when others then
                        bin_err.raise_error('crate not found');
                    end;
                    /

                    create or replace function crate_code_or_null(p_id number) return varchar2 is
                      v varchar2(10);
                    begin
                      select code into v from bin_crate where id = p_id;
                      return v;
                    exception
                      when others then
                        bin_err.raise_error('crate not found');
                        v := null;
                    end;
                    /
                    """.trimIndent()
                )
            ),
            FunctionWithoutReturnCheck()
        )
    }

    @Test
    fun aCallIntoAnotherFileHasTheFlowOfTheProcedureItBinds() {
        ProjectPlSqlCheckVerifier.verify(
            listOf(
                ProjectTestSource(
                    "pk_ledger.sql",
                    """
                    create or replace package pk_ledger as
                      procedure fail(p_text varchar2);
                      procedure note(p_text varchar2);
                      procedure fail_or_note(p_code number);
                      procedure only_declared(p_text varchar2);
                      procedure pick(p_code number);
                      procedure pick(p_text varchar2);
                      procedure fail_in_loop;
                      procedure note_through_helper(p_text varchar2);
                      procedure fail_through_helper(p_text varchar2);
                    end;
                    /

                    create or replace package body pk_ledger as
                      procedure helper_fail(p_text varchar2) is
                      begin
                        raise_application_error(-20001, p_text);
                      end;

                      procedure fail(p_text varchar2) is
                      begin
                        raise_application_error(-20001, p_text);
                      end;

                      procedure note(p_text varchar2) is
                      begin
                        insert into ledger_line (text) values (p_text);
                      end;

                      procedure fail_or_note(p_code number) is
                      begin
                        if p_code > 0 then
                          raise no_data_found;
                        end if;
                        note('code ' || p_code);
                      end;

                      procedure pick(p_code number) is
                      begin
                        raise_application_error(-20002, 'no code ' || p_code);
                      end;

                      procedure pick(p_text varchar2) is
                      begin
                        null;
                      end;

                      procedure fail_in_loop is
                        n pls_integer := 0;
                      begin
                        <<outer>>
                        loop
                          n := n + 1;
                          case when n > 10 then raise value_error; else null; end case;
                          for i in 1 .. n loop
                            exit outer when i > 100;
                          end loop;
                        end loop outer;
                        fail('never');
                      end;

                      procedure note_through_helper(p_text varchar2) is
                        procedure local_note is
                        begin
                          note(p_text);
                        end;
                      begin
                        local_note;
                      end;

                      procedure fail_through_helper(p_text varchar2) is
                      begin
                        begin
                          helper_fail(p_text);
                        exception
                          when others then
                            pk_ledger.fail(sqlerrm);
                        end;
                      end;
                    end;
                    /
                    """.trimIndent()
                ),
                ProjectTestSource(
                    "dbms_lock.sql",
                    """
                    create or replace package dbms_lock as
                      procedure sleep(p_seconds number);
                    end;
                    /

                    create or replace package body dbms_lock as
                      procedure sleep(p_seconds number) is
                      begin
                        raise program_error;
                      end;
                    end;
                    /
                    """.trimIndent()
                ),
                ProjectTestSource(
                    "callers.sql",
                    """
                    create or replace function after_fail(p_id number) return number is
                    begin
                      if p_id > 0 then
                        return p_id * 2;
                      end if;
                      pk_ledger.fail('no total');
                    end;
                    /

                    create or replace function after_note(p_id number) return number is -- Noncompliant [[secondary=+6]]
                    begin
                      if p_id > 0 then
                        return p_id * 2;
                      end if;
                      pk_ledger.note('no total');
                    end;
                    /

                    create or replace function after_fail_or_note(p_id number) return number is -- Noncompliant
                    begin
                      if p_id > 0 then
                        return p_id;
                      end if;
                      pk_ledger.fail_or_note(p_id);
                    end;
                    /

                    create or replace function after_only_declared(p_id number) return number is
                    begin
                      if p_id > 0 then
                        return p_id;
                      end if;
                      pk_ledger.only_declared('none');
                    end;
                    /

                    create or replace function after_failing_overload(p_id number) return number is
                    begin
                      if p_id > 0 then
                        return p_id;
                      end if;
                      pk_ledger.pick(p_id);
                    end;
                    /

                    create or replace function after_returning_overload(p_id number) return number is -- Noncompliant
                    begin
                      if p_id > 0 then
                        return p_id;
                      end if;
                      pk_ledger.pick('text');
                    end;
                    /

                    create or replace function after_endless_loop(p_id number) return number is
                    begin
                      if p_id > 0 then
                        return p_id;
                      end if;
                      pk_ledger.fail_in_loop;
                    end;
                    /

                    create or replace function after_local_helper(p_id number) return number is -- Noncompliant
                    begin
                      if p_id > 0 then
                        return p_id;
                      end if;
                      pk_ledger.note_through_helper('x');
                    end;
                    /

                    create or replace function after_handler_fail(p_id number) return number is
                    begin
                      if p_id > 0 then
                        return p_id;
                      end if;
                      pk_ledger.fail_through_helper('x');
                    end;
                    /

                    create or replace function after_put_line(p_id number) return varchar2 is -- Noncompliant
                    begin
                      if p_id > 0 then
                        return 'positive';
                      end if;
                      sys.dbms_output.put_line('no label');
                    end;
                    /

                    create or replace function after_unqualified_put_line(p_id number) return varchar2 is -- Noncompliant
                    begin
                      if p_id > 0 then
                        return 'positive';
                      end if;
                      dbms_output.put_line('no label');
                    end;
                    /

                    create or replace function after_project_dbms(p_id number) return varchar2 is
                    begin
                      if p_id > 0 then
                        return 'positive';
                      end if;
                      dbms_lock.sleep(1);
                    end;
                    /
                    """.trimIndent()
                )
            ),
            FunctionWithoutReturnCheck()
        )
    }
}
