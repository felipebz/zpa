//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.annotations

/**
 * Marks a rule check that also visits the SQL text of dynamic statements.
 *
 * For each file, after the file's own nodes and before `leaveFile`, such a check visits the parsed text of every
 * `EXECUTE IMMEDIATE`, `OPEN … FOR` without a static query and `DBMS_SQL.PARSE` whose text is written in the statement
 * and parses with its holes in place (see [com.felipebz.zpa.api.PlSqlVisitorContext.dynamicSql]). A text held in a
 * variable, and a text nested in another text, are not visited. Node, syntax view and token callbacks run on the text;
 * comment callbacks do not, since a comment inside a literal is no comment of the file.
 *
 * Issues are reported in the scanned file, inside the literal that writes the reported code. An issue on a placeholder,
 * or on a name or literal that holds one, is dropped. Any other effect of a hole is the check's to judge: a hole may
 * write more than a name ([com.felipebz.zpa.api.dynamicsql.DynamicSqlText.writesOnlyValue]), and
 * [com.felipebz.zpa.api.PlSqlVisitorContext.dynamicSqlTextOf] gives the text of a node. The context answers a node of
 * the text about the text, or with an unknown or unavailable answer.
 *
 * Only rule checks run on texts: a visitor given to the scanner for a scan alone, as extra visitor, never does.
 */
@ZpaExperimentalApi
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS)
public annotation class VisitsDynamicSql
