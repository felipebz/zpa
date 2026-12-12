//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.semantics

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi

/**
 * The exception a name in a `RAISE` statement, a `WHEN` handler or the first argument of `PRAGMA EXCEPTION_INIT` names,
 * as the local name resolution decides it.
 */
@ZpaExperimentalApi
public sealed interface ExceptionBinding {
    /** A user-defined exception: two names name the same exception when their [exception]s are equal. */
    public class Declared(public val exception: ExceptionDeclaration) : ExceptionBinding {
        override fun toString(): String = "Declared($exception)"
    }

    /**
     * A predefined exception of package STANDARD (`NO_DATA_FOUND`…) that no declaration of the file redeclares. Never
     * the target of `PRAGMA EXCEPTION_INIT`, which is [Invalid] for it.
     */
    public class Predefined(public val name: String) : ExceptionBinding {
        override fun equals(other: Any?): Boolean = other is Predefined && name == other.name

        override fun hashCode(): Int = name.hashCode()

        override fun toString(): String = "Predefined($name)"
    }

    /**
     * No declaration of the file and not predefined: a schema object's exception (`pkg.e`), or an undeclared name. Never
     * the target of `PRAGMA EXCEPTION_INIT`, which is [Invalid] for it.
     */
    public object NotLocal : ExceptionBinding {
        override fun toString(): String = "NotLocal"
    }

    /**
     * The name binds something Oracle rejects here: another kind of declaration, a duplicate, a later declaration. For
     * the target of `PRAGMA EXCEPTION_INIT` also every exception not declared earlier in the same declarative part: an
     * enclosing block's or subprogram's, a package specification's (from a package body), a predefined or an undeclared
     * one, and a qualified name.
     */
    public object Invalid : ExceptionBinding {
        override fun toString(): String = "Invalid"
    }

    /**
     * Not decided; [reasons] says what the analysis could not see. Never a proof.
     *
     * [candidate] is the one exception the name would bind if the [reasons] did not apply, as far as the declarations
     * already visible tell. It is null for a qualified name, when no exception is visible, when several declarations
     * are, when the one found is declared after the name or is not an exception, and for the target of `PRAGMA
     * EXCEPTION_INIT` unless it is declared earlier in the pragma's own declarative part. It is a hint, not a binding:
     * it takes no part in the textual form.
     */
    public class Unknown(reasons: Set<Uncertainty>, public val candidate: ExceptionDeclaration? = null) : ExceptionBinding {
        public val reasons: Set<Uncertainty> = reasons.toSet()

        override fun equals(other: Any?): Boolean = other is Unknown && reasons == other.reasons && candidate == other.candidate

        override fun hashCode(): Int = reasons.hashCode() * 31 + candidate.hashCode()

        override fun toString(): String = "Unknown$reasons"
    }

    /** No evidence: the file was not analyzed, or the node is not such a name. */
    public class Unavailable(public val reason: Unavailability) : ExceptionBinding {
        override fun equals(other: Any?): Boolean = other is Unavailable && reason == other.reason

        override fun hashCode(): Int = reason.hashCode()

        override fun toString(): String = "Unavailable($reason)"
    }
}

/** Where a user-defined exception is declared. */
@ZpaExperimentalApi
public enum class ExceptionScope {
    /** A block's declarations (an anonymous block, or a block inside a subprogram). */
    BLOCK,

    /** A subprogram's own declarations. */
    SUBPROGRAM,

    /** A trigger's declarations. */
    TRIGGER,

    PACKAGE_SPECIFICATION,
    PACKAGE_BODY
}

/**
 * A user-defined exception: equal for the same declaration. [line] and [column] are its name's position in this file;
 * both are null for a declaration in a package specification in another file.
 */
@ZpaExperimentalApi
public class ExceptionDeclaration internal constructor(
    private val key: String,
    public val scope: ExceptionScope,
    public val line: Int?,
    public val column: Int?,
    public val errorCode: ExceptionErrorCode
) {
    override fun equals(other: Any?): Boolean = other is ExceptionDeclaration && key == other.key

    override fun hashCode(): Int = key.hashCode()

    override fun toString(): String = "$scope" + (line?.let { "@$it:$column" } ?: "") + (if (errorCode == ExceptionErrorCode.None) "" else " $errorCode")
}

/**
 * Whether a `PRAGMA EXCEPTION_INIT` ties a user-defined exception to an error code. Oracle raises such an exception as
 * that error, and handlers match it by the code: any handler naming an exception with the same code, or the predefined
 * exception for it, catches it. Only a pragma whose target is [ExceptionBinding.Declared] (the exception declared earlier
 * in the pragma's own declarative part) gives a code; a pragma elsewhere ties nothing.
 */
@ZpaExperimentalApi
public sealed interface ExceptionErrorCode {
    /** No pragma: raised as "User-Defined Exception" (`SQLCODE` 1), caught only by a handler naming this declaration. */
    public object None : ExceptionErrorCode {
        override fun toString(): String = "None"
    }

    /** Tied to [code]; null when the code is not written as an integer literal. */
    public class Associated(public val code: Int?) : ExceptionErrorCode {
        override fun equals(other: Any?): Boolean = other is Associated && code == other.code

        override fun hashCode(): Int = code.hashCode()

        override fun toString(): String = "Associated($code)"
    }

    /** A pragma may exist that the analysis cannot see; [reasons] says why. Never a proof of [None]. */
    public class Unknown(reasons: Set<Uncertainty>) : ExceptionErrorCode {
        public val reasons: Set<Uncertainty> = reasons.toSet()

        override fun equals(other: Any?): Boolean = other is Unknown && reasons == other.reasons

        override fun hashCode(): Int = reasons.hashCode()

        override fun toString(): String = "Unknown$reasons"
    }
}
