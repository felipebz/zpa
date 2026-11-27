//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.semantics

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi

/**
 * Whether a declaration is used, as the local name resolution of its file decides it.
 *
 * Only [Unused] is a proven absence of uses. [Unknown] is never one: the analysis could not rule out a use, and a
 * check must not report it as unused.
 */
@ZpaExperimentalApi
public sealed interface UsageEvidence {
    /** A reference of the file certainly names the declaration. */
    public object Used : UsageEvidence {
        override fun toString(): String = "Used"
    }

    /**
     * Proven: no reference names the declaration, and every region the name is visible in is complete (nothing the
     * analysis cannot see may hold a use).
     */
    public object Unused : UsageEvidence {
        override fun toString(): String = "Unused"
    }

    /** Neither a certain use nor a proven absence; [reasons] says what could hold a use. Never a proven absence. */
    public class Unknown(reasons: Set<Uncertainty>) : UsageEvidence {
        public val reasons: Set<Uncertainty> = reasons.toSet()

        override fun equals(other: Any?): Boolean = other is Unknown && reasons == other.reasons

        override fun hashCode(): Int = reasons.hashCode()

        override fun toString(): String = "Unknown$reasons"
    }

    /** No evidence at all: see [reason]. A check reports nothing for such a declaration. */
    public class Unavailable(public val reason: Unavailability) : UsageEvidence {
        override fun equals(other: Any?): Boolean = other is Unavailable && reason == other.reason

        override fun hashCode(): Int = reason.hashCode()

        override fun toString(): String = "Unavailable($reason)"
    }
}

/**
 * What may hold the answer a semantic query of the visitor context could not decide: the reasons of every query's
 * `Unknown` (name, call, cursor, field, exception and usage evidence, value categories, declared types).
 */
@ZpaExperimentalApi
public enum class Uncertainty {
    /** A name in SQL that names the declaration unless the statement's relations have a column of that name. */
    SQL_NAME_MAY_BE_COLUMN,

    /**
     * A reference names the declaration, but its lookup relied on a declaration outside the file (a package
     * specification or a supertype) that may declare the same name.
     */
    DECLARATION_OUTSIDE_FILE,

    /**
     * Conditional-compilation text in a region the name is visible in mentions the name, or may change the block
     * structure.
     */
    CONDITIONAL_COMPILATION,

    /** A SQL*Plus substitution (`&name`) touches a region the name is visible in. */
    SUBSTITUTION,

    /** The parser recovered from a syntax error in a region the name is visible in. */
    PARSE_RECOVERY,

    /** Other source text the analysis discarded, or a declaration it could not extract, in a region the name is visible in. */
    INCOMPLETE_SOURCE,

    /** A reference of the same name that the analysis does not model is written where the declaration is visible. */
    UNSUPPORTED_REFERENCE,

    /** The declaration is visible outside the file (a package specification member): other units may use it. */
    VISIBLE_OUTSIDE_FILE
}

/** Why a semantic query of the visitor context gives no evidence: the reason of every query's `Unavailable`. */
@ZpaExperimentalApi
public enum class Unavailability {
    /** The local analysis of the file did not complete (a failure was logged): nothing is known about it. */
    FILE_NOT_ANALYZED,

    /**
     * The node is not a declaration this evidence covers: not a variable, exception, cursor, parameter or cursor
     * parameter declaration, or one the local analysis holds no declaration for (a call specification's parameters).
     */
    NOT_A_COVERED_DECLARATION,

    /** The node is not a name the query covers (for example a qualified name, or a name outside an expression). */
    NOT_A_COVERED_NAME
}
