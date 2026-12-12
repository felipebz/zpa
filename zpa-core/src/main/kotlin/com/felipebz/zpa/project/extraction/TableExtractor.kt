//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.project.extraction

import com.felipebz.flr.api.GenericTokenType
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.project.ProjectCheckConditions
import com.felipebz.zpa.project.*

/**
 * `CREATE [GLOBAL TEMPORARY] TABLE` and `ALTER TABLE` statements, read with the value-based token operations. A
 * statement holding text the lexer discarded (conditional compilation, unreadable text) is left out.
 */
@OptIn(ZpaExperimentalApi::class)
internal class TableExtractor(private val stream: TokenStream, private val bounds: UnitBounds, private val discardedText: DiscardedSourceText) {

    fun tables(): List<SourceTable> = statements("CREATE", ::tableAt)

    fun alteredTables(): List<AlteredTable> = statements("ALTER", ::alteredAt)

    private fun <T : Any> statements(keyword: String, read: (Int) -> T?): List<T> {
        val found = ArrayList<T>()
        var cursor = 0
        while (cursor < stream.tokens.size) {
            val start = stream.nextValue(cursor, keyword) ?: break
            cursor = start + 1
            if (stream.isKeyword(start, keyword)) read(start)?.let(found::add)
        }
        return immutableList(found)
    }

    private fun tableAt(create: Int): SourceTable? {
        var index = create + 1
        if (word(index) == "GLOBAL" && word(index + 1) == "TEMPORARY") index += 2
        if (word(index) != "TABLE") return null
        index++
        if (word(index) == "IF" && word(index + 1) == "NOT" && word(index + 2) == "EXISTS") index += 3
        val (name, afterName) = stream.qualifiedName(index) ?: return null
        if (name.segments.size > 2) return null
        val end = minOf(bounds.statementEnd(afterName), stream.tokens.size - 1)
        if (discardedText.scan(stream.tokens, create, end).kinds.isNotEmpty()) return null
        val owner = name.segments.takeIf { it.size == 2 }?.first()
        return when (word(afterName)) {
            // An object table: its columns are the attributes of its type.
            "OF" -> SourceTable(
                stream.fileId, owner, name.last, emptyList(), columnsComplete = false, tokenIndex = create,
                typeNames = listOfNotNull(stream.qualifiedName(afterName + 1)?.first)
            )
            // Created from a query: the columns are the query's.
            "AS" -> SourceTable(stream.fileId, owner, name.last, emptyList(), columnsComplete = false, tokenIndex = create)
            "(" -> relational(create, owner, name.last, afterName, end)
            else -> null
        }
    }

    private fun relational(create: Int, owner: OracleIdentifier?, name: OracleIdentifier, open: Int, end: Int): SourceTable? {
        val close = stream.matching(open)
        if (close > end) return null
        val after = close + 1
        // External tables are left out; a query after the list names its columns only.
        if (stream.firstAtTopLevel(after, setOf("EXTERNAL"), end + 1) != null) return null
        val query = isQuery(after, end)
        val items = items(open, close)
        if (query) return SourceTable(stream.fileId, owner, name, emptyList(), columnsComplete = false, tokenIndex = create)
        val notNull = items.flatMap(::notNullColumns).toSet()
        val columnItems = items.filter { !isConstraint(it.first) }
        val columns = columnItems.map { column(it) ?: return null }
        if (columns.map { it.name }.toSet().size != columns.size) return null
        return SourceTable(
            stream.fileId, owner, name,
            columns.map { if (it.name in notNull && !it.notNull) SourceColumn(it.name, it.datatype, it.invisible, true) else it },
            columnsComplete = true, tokenIndex = create, typeNames = columnItems.mapNotNull(::datatypeName)
        )
    }

    /** The type a column's datatype names, `REF` skipped; null for a datatype of other shape. */
    private fun datatypeName(item: IntRange): QualifiedName? {
        val typeEnd = (item.first + 1..item.last).firstOrNull { word(it) in COLUMN_CLAUSES && depthAt(item.first + 1, it) == 0 } ?: (item.last + 1)
        val start = item.first + 1 + if (word(item.first + 1) == "REF") 1 else 0
        if (start >= typeEnd) return null
        return stream.qualifiedName(start)?.first?.takeIf { it.segments.size <= 2 }
    }

    /** The depth-0 comma-separated items between [open] and [close]. */
    private fun items(open: Int, close: Int): List<IntRange> {
        val parts = ArrayList<IntRange>()
        var depth = 0
        var start = open + 1
        for (index in open + 1 until close) {
            when (word(index)) {
                "(" -> depth++
                ")" -> depth--
                "," -> if (depth == 0) {
                    if (index > start) parts += start until index
                    start = index + 1
                }
            }
        }
        if (close > start) parts += start until close
        return parts
    }

    /**
     * Whether the item at [index] is an out-of-line constraint, a supplemental log group or a period. `UNIQUE` and
     * `CHECK` are reserved words; Oracle also takes the other words that start one as a column name (`ref varchar2(20)`,
     * `primary number`), which the words after them tell apart.
     */
    private fun isConstraint(index: Int): Boolean = when (word(index)) {
        "UNIQUE", "CHECK" -> true
        "PRIMARY", "FOREIGN" -> word(index + 1) == "KEY"
        "REF" -> word(index + 1) == "("
        "SCOPE", "PERIOD" -> word(index + 1) == "FOR"
        "SUPPLEMENTAL" -> word(index + 1) == "LOG"
        // After the constraint's name.
        "CONSTRAINT" -> word(index + 2) in NAMED_CONSTRAINTS
        else -> false
    }

    /**
     * The upper-cased text of the token at [index] when it can be a keyword or punctuation; empty for a quoted
     * identifier, which is always a name (`"CHECK"` is a column, not the start of a constraint).
     */
    private fun word(index: Int): String =
        if (stream.tokens.getOrNull(index)?.originalValue?.startsWith('"') == true) "" else stream.valueAt(index)

    /**
     * The columns an enforced out-of-line constraint keeps from null: those a `PRIMARY KEY (…)` lists, or those its
     * `CHECK (…)` condition requires to be not null ([ProjectCheckConditions.notNullColumns]).
     */
    private fun notNullColumns(item: IntRange): List<OracleIdentifier> {
        if (!isConstraint(item.first)) return emptyList()
        val top = item.filter { depthAt(item.first, it) == 0 }
        if (top.any(::unenforcedAt)) return emptyList()
        val key = top.firstOrNull { word(it) == "CHECK" || word(it) == "PRIMARY" && word(it + 1) == "KEY" } ?: return emptyList()
        if (word(key) == "CHECK") return checkedColumns(key)
        val open = key + 2
        if (word(open) != "(") return emptyList()
        val close = stream.matching(open)
        return items(open, close).mapNotNull { part -> stream.identifierAt(part.first)?.first?.takeIf { part.first == part.last } }
    }

    /** The columns the condition of the `CHECK` at [check] requires to be not null. */
    private fun checkedColumns(check: Int): List<OracleIdentifier> {
        val open = check + 1
        if (word(open) != "(") return emptyList()
        val condition = (open + 1 until stream.matching(open)).joinToString(" ") { stream.tokens[it].originalValue }
        return ProjectCheckConditions.notNullColumns(condition).map { it.identifier }
    }

    /**
     * Whether the word at [index] leaves a constraint unenforced for every row: `DISABLE`, `NOVALIDATE`, which leaves
     * the rows already there unchecked, or `DEFERRABLE` and `INITIALLY DEFERRED`, which let a row in until the commit.
     */
    private fun unenforcedAt(index: Int): Boolean = when (word(index)) {
        "DISABLE", "NOVALIDATE" -> true
        "DEFERRABLE" -> word(index - 1) != "NOT"
        "INITIALLY" -> word(index + 1) == "DEFERRED"
        else -> false
    }

    /** A column definition: its name, the datatype written up to its first clause, and its inline constraints. */
    private fun column(item: IntRange): SourceColumn? {
        val name = stream.identifierAt(item.first)?.first ?: return null
        val typeEnd = (item.first + 1..item.last).firstOrNull { word(it) in COLUMN_CLAUSES && depthAt(item.first + 1, it) == 0 } ?: (item.last + 1)
        val datatype = (item.first + 1 until typeEnd).takeIf { !it.isEmpty() }?.let(::datatypeText)
        val clauses = (typeEnd..item.last).filter { depthAt(typeEnd, it) == 0 }
        // An identity column has an implicit NOT NULL constraint.
        val identity = clauses.any { word(it) == "IDENTITY" }
        return SourceColumn(name, datatype, clauses.any { word(it) == "INVISIBLE" }, identity || enforced(name, clauses))
    }

    /** Whether the inline constraints of [clauses] hold an enforced `NOT NULL`, `PRIMARY KEY` or `CHECK` keeping [column] from null. */
    private fun enforced(column: OracleIdentifier, clauses: List<Int>): Boolean {
        val starts = clauses.filter {
            word(it) in INLINE_STARTS && !(word(it) == "NULL" && word(it - 1) == "NOT") && !(word(it) == "NOT" && word(it + 1) == "DEFERRABLE")
        }
        return starts.indices.any { i ->
            val start = starts[i]
            val strong = (word(start) == "NOT" && word(start + 1) == "NULL") ||
                (word(start) == "PRIMARY" && word(start + 1) == "KEY") ||
                (word(start) == "CHECK" && column in checkedColumns(start))
            val until = starts.getOrNull(i + 1) ?: (clauses.last() + 1)
            strong && clauses.none { it in start until until && unenforcedAt(it) }
        }
    }

    private fun depthAt(from: Int, index: Int): Int {
        var depth = 0
        for (i in from until index) when (word(i)) {
            "(" -> depth++
            ")" -> depth--
        }
        return depth
    }

    /** The datatype's tokens as one text, a space only between two words. */
    private fun datatypeText(range: IntRange): String = buildString {
        for (index in range) {
            val value = stream.tokens[index].value.let { if (it.startsWith("\"")) it else it.uppercase() }
            if (isNotEmpty() && (last().isLetterOrDigit() || last() == ')' || last() == '"') && (value.first().isLetterOrDigit() || value.first() == '"')) append(' ')
            append(value)
        }
    }

    /**
     * Whether the clauses from [start] to [end] hold the query of `CREATE TABLE … AS`: `AS` at the top level followed by
     * `SELECT` or `WITH`, directly or inside parentheses. Another `AS (`, such as a LOB's `STORE AS (…)`, is no query.
     */
    private fun isQuery(start: Int, end: Int): Boolean {
        var depth = 0
        for (index in start..end) {
            when (word(index)) {
                "(" -> depth++
                ")" -> depth--
                "AS" -> if (depth == 0) {
                    val next = word(index + 1)
                    if (next in QUERY_STARTS || next == "(" && word(index + 2) in QUERY_STARTS) return true
                }
            }
        }
        return false
    }

    private fun alteredAt(alter: Int): AlteredTable? {
        if (word(alter + 1) != "TABLE") return null
        val (name, afterName) = stream.qualifiedName(alter + 2) ?: return null
        if (name.segments.size > 2) return null
        val end = minOf(bounds.statementEnd(afterName), stream.tokens.size - 1)
        val actions = (afterName..end).filter { depthAt(afterName, it) == 0 && stream.tokens[it].type !== GenericTokenType.EOF }
        val changes = actions.mapNotNullTo(HashSet(), ::change)
        if (changes.isEmpty()) return null
        val notNull = actions.filter { word(it) == "ADD" }.flatMapTo(HashSet()) { addedNotNull(it, actions) }
        return AlteredTable(name.segments.takeIf { it.size == 2 }?.first(), name.last, changes, notNull)
    }

    /**
     * The columns the constraints the `ADD` at [add] adds keep from null, as out-of-line constraints of a `CREATE TABLE`
     * do. Without parentheses, the constraint runs up to the next action of the statement, among its top-level [actions].
     */
    private fun addedNotNull(add: Int, actions: List<Int>): List<OracleIdentifier> {
        val next = add + 1
        if (word(next) == "(") return items(next, stream.matching(next)).flatMap(::notNullColumns)
        val following = actions.firstOrNull { it > next && word(it) in ACTIONS }
        val last = following?.minus(1) ?: actions.last()
        return if (last >= next) notNullColumns(next..last) else emptyList()
    }

    /** The change the action word at [index] of an `ALTER TABLE` makes, null for a word that starts none. */
    private fun change(index: Int): TableChange? {
        val next = word(index + 1)
        return when (word(index)) {
            // A partition or a supplemental log group adds no column.
            "ADD" -> if (next in PARTITIONS || next == "SUPPLEMENTAL") null
                else if (addsOnlyConstraints(index)) TableChange.ADDS_CONSTRAINTS else TableChange.ADDS
            "MODIFY", "DROP" -> when (next) {
                in CONSTRAINT_TARGETS -> if ((next == "PRIMARY" || next == "FOREIGN") && word(index + 2) != "KEY") TableChange.COLUMNS else TableChange.CONSTRAINTS
                in PARTITIONS -> null
                else -> TableChange.COLUMNS
            }
            "RENAME" -> when (next) {
                "CONSTRAINT" -> TableChange.CONSTRAINTS
                in PARTITIONS -> null
                // A column renamed, or the table: the columns written are no longer under this name.
                else -> TableChange.COLUMNS
            }
            "SET" -> TableChange.COLUMNS.takeIf { next == "UNUSED" }
            "DISABLE" -> TableChange.CONSTRAINTS
            "ENABLE" -> TableChange.CONSTRAINTS.takeIf { next == "NOVALIDATE" }
            else -> null
        }
    }

    /**
     * Whether the `ADD` at [index] adds only out-of-line constraints (`ADD CONSTRAINT …`, `ADD PRIMARY KEY (…)`, or such
     * items alone inside `ADD ( … )`): a constraint adds no column.
     */
    private fun addsOnlyConstraints(index: Int): Boolean {
        val next = index + 1
        if (word(next) in CONSTRAINT_TARGETS) return isConstraint(next)
        if (word(next) != "(") return false
        val items = items(next, stream.matching(next))
        return items.isNotEmpty() && items.all { word(it.first) in CONSTRAINT_TARGETS && isConstraint(it.first) }
    }

    private companion object {
        val NAMED_CONSTRAINTS = setOf("PRIMARY", "UNIQUE", "FOREIGN", "CHECK")
        val COLUMN_CLAUSES = setOf(
            "DEFAULT", "NOT", "NULL", "CONSTRAINT", "PRIMARY", "UNIQUE", "REFERENCES", "CHECK", "GENERATED", "AS", "INVISIBLE",
            "VISIBLE", "ENCRYPT", "COLLATE", "SORT", "VIRTUAL", "DOMAIN", "ANNOTATIONS", "RESERVABLE"
        )
        val INLINE_STARTS = setOf("NOT", "NULL", "CONSTRAINT", "PRIMARY", "UNIQUE", "REFERENCES", "CHECK")
        val ACTIONS = setOf("ADD", "MODIFY", "DROP", "RENAME", "SET")
        val QUERY_STARTS = setOf("SELECT", "WITH")
        val CONSTRAINT_TARGETS = setOf("CONSTRAINT", "PRIMARY", "UNIQUE", "FOREIGN", "CHECK")
        val PARTITIONS = setOf("PARTITION", "SUBPARTITION")
    }
}
