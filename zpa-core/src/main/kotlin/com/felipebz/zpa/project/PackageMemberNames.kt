//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.project

import java.util.*

/** Kind of a package specification member whose name was identified without producing a declaration fact. */
public enum class PackageMemberKind {
    CURSOR,
    VALUE,
    EXCEPTION,
    TYPE,
    SUBTYPE,
    PROCEDURE,
    FUNCTION
}

/** Why the member names of a package specification cannot be bounded: a missing name is then not proof of absence. */
public enum class MemberNameGap {
    /** Conditional-compilation text the lexer discarded inside the declaration region. */
    CONDITIONAL_COMPILATION,

    /** A SQL*Plus substitution the lexer discarded inside the declaration region. */
    SUBSTITUTION,

    /** Other source text the lexer discarded inside the declaration region. */
    DISCARDED_SOURCE_TEXT,

    /** Token positions could not be matched with the source text. */
    UNVERIFIED_SOURCE_POSITIONS,

    /** A declaration produced no fact and its leading name could not be identified. */
    UNIDENTIFIED_DECLARATION,

    /** A declaration had no `;` before the next subprogram: text between them may hide names. */
    UNTERMINATED_DECLARATION,

    /** A declaration may have absorbed the heading of another one (for example after a missing `;`). */
    SWALLOWED_DECLARATION
}

/** One member name of a specification that produced no fact, with the range of its whole declaration. */
public class PackageMemberName(public val name: OracleIdentifier, public val kind: PackageMemberKind, public val sourceRange: SourceRange) {
    override fun equals(other: Any?): Boolean =
        other is PackageMemberName && name == other.name && kind == other.kind && sourceRange == other.sourceRange

    override fun hashCode(): Int = Objects.hash(name, kind, sourceRange)

    override fun toString(): String = "$kind $name @ $sourceRange"
}

/**
 * Name coverage of one retained package specification. Members that produced facts are not repeated here: they are the
 * indexed occurrences inside the specification. [unretained] holds the identified names of every other declaration
 * (cursors, exceptions, dropped values, types or callables), in source order; [gaps] says why other names may exist.
 */
public class PackageMemberNameCoverage(
    unretained: List<PackageMemberName>,
    gaps: Collection<MemberNameGap>,
    /**
     * Range of the tokens between the first and the last conditional-compilation directive the lexer discarded. The
     * lexer keeps the tokens of `$THEN` branches, so a member overlapping this range may be absent for Oracle.
     */
    public val conditionalRange: SourceRange? = null,
    conditionalMentions: Set<String>? = null
) {
    /**
     * The lookup names the undecided conditional-compilation text of the region writes (its dropped text, conditions
     * included), as local semantics reads mentions; null when that text may change the block structure, or when there
     * is none to read.
     */
    public val conditionalMentions: Set<String>? = conditionalMentions?.let { Collections.unmodifiableSet(HashSet(it)) }

    public val unretained: List<PackageMemberName> = immutableList(unretained)

    public val gaps: Set<MemberNameGap> =
        Collections.unmodifiableSet(if (gaps.isEmpty()) EnumSet.noneOf(MemberNameGap::class.java) else EnumSet.copyOf(gaps))

    /** True when every declaration of the region has a fact or an identified name. */
    public val complete: Boolean get() = gaps.isEmpty()

    /**
     * True when the region's names are known for [name]: the coverage is complete, or its only gap is undecided
     * conditional text that does not write [name] and cannot change the block structure. A compilation that takes
     * another branch declares only names that text writes.
     */
    public fun completeFor(name: OracleIdentifier): Boolean = complete ||
        gaps == CONDITIONAL_ONLY && conditionalMentions?.contains(name.lookupName) == false

    /** True when the declaration [range] is present in every compilation of the specification. */
    public fun isUnconditional(range: SourceRange): Boolean {
        if (MemberNameGap.UNVERIFIED_SOURCE_POSITIONS in gaps) return false
        val conditional = conditionalRange ?: return true
        return !after(range.endLine, range.endColumn, conditional.startLine, conditional.startColumn) ||
            !after(conditional.endLine, conditional.endColumn, range.startLine, range.startColumn)
    }

    /** (line, column) a is strictly after b. */
    private fun after(aLine: Int, aColumn: Int, bLine: Int, bColumn: Int) = aLine > bLine || (aLine == bLine && aColumn > bColumn)

    override fun equals(other: Any?): Boolean =
        other is PackageMemberNameCoverage && unretained == other.unretained && gaps == other.gaps &&
            conditionalRange == other.conditionalRange && conditionalMentions == other.conditionalMentions

    override fun hashCode(): Int = Objects.hash(unretained, gaps, conditionalRange, conditionalMentions)

    private companion object {
        val CONDITIONAL_ONLY: Set<MemberNameGap> = EnumSet.of(MemberNameGap.CONDITIONAL_COMPILATION)
    }

    override fun toString(): String = "PackageMemberNameCoverage(unretained=$unretained, gaps=$gaps, conditionalRange=$conditionalRange)"
}

/**
 * What a package specification says about a member name at a reference. Oracle rejects every reference whose
 * first segment matches a member declared later in the same specification, or whose own declaration contains it, so
 * only [DECLARED_BEFORE] is a capture; both exclude a schema-level reading of the name. Members inside a
 * conditional-compilation span count only when the outcome is the same with or without them.
 */
public enum class MemberNameStatus {
    /** Some unconditional member, and every member with the name, is completely declared before the reference. */
    DECLARED_BEFORE,

    /** Some unconditional member with the name is declared after the reference or contains it: Oracle rejects it. */
    REJECTED,

    /**
     * No member has the name, and the specification's name coverage is complete for it (conditional text that does not
     * write the name leaves it complete, see [PackageMemberNameCoverage.completeFor]).
     */
    NOT_DECLARED,

    /** Presence or order of the name is not proven: gaps, conditional members, or coverage not recorded. */
    UNKNOWN
}

/** The members matched for a name, and the resulting status. */
public class MemberNameEvidence(public val status: MemberNameStatus, members: List<SourceRange>) {
    /** Declaration ranges of the matching members (facts and unretained names), in source order. */
    public val members: List<SourceRange> = immutableList(members)
}

/**
 * The names one package body declares at its own level, outside its subprograms: variables, constants, types,
 * subtypes, cursors, exceptions and subprograms (forward declarations included), each with the range of its whole
 * declaration. Unlike a specification's coverage, [names] lists every such declaration, facts included, in source
 * order; its gaps say why other names may exist. [sourceRange] is the body unit's range.
 */
public class PackageBodyMemberNames(public val owner: QualifiedName, public val sourceRange: SourceRange, public val names: PackageMemberNameCoverage) {
    override fun toString(): String = "PackageBodyMemberNames($owner @ $sourceRange, $names)"
}

/** Member-name evidence of one package specification occurrence or body; positions are compared only within that unit. */
public object PackageMemberNames {
    /**
     * Evidence for [name] in the specification [unit] (an indexed package specification occurrence). [reference] is
     * the range of a reference written inside that same specification, or null for a reference outside it (a package
     * body or a caller), where every specification member precedes the reference.
     */
    public fun at(index: ProjectSymbolIndex, unit: IndexedDeclaration, name: OracleIdentifier, reference: SourceRange?): MemberNameEvidence {
        val spec = unit.declaration as PackageDeclaration
        require(spec.role == DeclarationRole.SPECIFICATION) { "A package specification occurrence is required" }
        require(reference == null || (reference.fileId == spec.fileId && contains(spec.sourceRange, reference))) {
            "The reference must lie inside the specification"
        }
        val retained = members(index, unit, name).map { it.sourceRange }
        val unretained = spec.memberNames?.unretained.orEmpty().filter { it.name == name }.map { it.sourceRange }
        return evidence(retained + unretained, spec.memberNames, name, reference)
    }

    /**
     * Evidence for [name] at [reference], a range inside [body] (a declaration of the body's own level or inside one of
     * its subprograms). A body-level declaration of the name captures the first segment of a reference after it;
     * Oracle rejects a reference to one declared later, or whose own declaration contains it, as in a specification.
     */
    public fun inBody(body: PackageBodyMemberNames, name: OracleIdentifier, reference: SourceRange): MemberNameEvidence {
        require(reference.fileId == body.sourceRange.fileId && contains(body.sourceRange, reference)) { "The reference must lie inside the body" }
        return evidence(body.names.unretained.filter { it.name == name }.map { it.sourceRange }, body.names, name, reference)
    }

    private fun evidence(ranges: List<SourceRange>, coverage: PackageMemberNameCoverage?, name: OracleIdentifier, reference: SourceRange?): MemberNameEvidence {
        val members = ranges.sortedWith(compareBy({ it.startLine }, { it.startColumn }))
        val (certain, conditional) = members.partition { coverage?.isUnconditional(it) ?: false }
        val status = when {
            reference != null && certain.any { !completedBefore(it, reference) } -> MemberNameStatus.REJECTED
            certain.isNotEmpty() && (reference == null || conditional.all { completedBefore(it, reference) }) ->
                MemberNameStatus.DECLARED_BEFORE
            members.isEmpty() && coverage?.completeFor(name) == true -> MemberNameStatus.NOT_DECLARED
            else -> MemberNameStatus.UNKNOWN
        }
        return MemberNameEvidence(status, members)
    }

    /** The retained declarations of [name] in the specification [unit], in index order (unretained names excluded). */
    public fun members(index: ProjectSymbolIndex, unit: IndexedDeclaration, name: OracleIdentifier): List<ProjectDeclaration> {
        val spec = unit.declaration as PackageDeclaration
        // Every match, wherever the lookup was made from: the members are those inside this specification.
        return index.preferring(null).findOccurrences(spec.name.append(name))
            .map { it.declaration }
            .filter { it !is PackageDeclaration && it.fileId == spec.fileId && contains(spec.sourceRange, it.sourceRange) }
    }

    private fun completedBefore(member: SourceRange, reference: SourceRange): Boolean =
        member.endLine < reference.startLine || (member.endLine == reference.startLine && member.endColumn <= reference.startColumn)

    private fun contains(outer: SourceRange, inner: SourceRange): Boolean =
        (outer.startLine < inner.startLine || (outer.startLine == inner.startLine && outer.startColumn <= inner.startColumn)) &&
            (inner.endLine < outer.endLine || (inner.endLine == outer.endLine && inner.endColumn <= outer.endColumn))
}
