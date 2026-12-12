//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.semantics

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.project.ProjectArgumentType
import com.felipebz.zpa.api.project.ProjectMethodCallResolution
import com.felipebz.zpa.api.project.ProjectSnapshot
import com.felipebz.zpa.api.project.ProjectTypedCallResolution

/**
 * What the file's local analysis decided for one call: the project's resolution, narrowed by the types of the written
 * actuals, of a call whose callee is not declared in the file, the binding of a method call to the methods of an object
 * type the project holds, or the local resolution of a call of the file's own subprograms. [KeptLocal] and
 * [Unavailable] answers are never a proof.
 */
@ZpaExperimentalApi
public sealed interface CallBinding {
    /**
     * The first segment of the name is proven not declared in the file: the call went to the project, which resolved
     * the written name and narrowed its candidates by the types of the actuals. [resolution] is that result as computed,
     * with its status, selected candidate, structural candidates and evaluations; a status other than
     * [ProjectTypedCallResolution.Status.RESOLVED] proves nothing about Oracle.
     */
    public class Project(public val resolution: ProjectTypedCallResolution) : CallBinding {
        override fun equals(other: Any?): Boolean = other is Project && resolution == other.resolution

        override fun hashCode(): Int = resolution.hashCode()

        override fun toString(): String = "Project(${resolution.status})"
    }

    /**
     * The whole name names a subprogram set of the file (or a method set, called alone or through `SELF` in a type
     * body). [selected] is the subprogram the call binds, present only for [LocalCallStatus.RESOLVED]; [candidates]
     * holds one declaration per subprogram of the set, empty for [LocalCallStatus.INVALID_NOTATION]. For
     * [LocalCallStatus.INCOMPLETE] they are the subprograms of the set the file shows: a hint, not a proof, since hidden
     * text may add others, and the call binds none of them.
     */
    public class Local(public val status: LocalCallStatus, public val selected: NameDeclaration?, candidates: List<NameDeclaration>) : CallBinding {
        public val candidates: List<NameDeclaration> = candidates.toList()

        override fun equals(other: Any?): Boolean = other is Local && status == other.status && selected == other.selected && candidates == other.candidates

        override fun hashCode(): Int = (status.hashCode() * 31 + selected.hashCode()) * 31 + candidates.hashCode()

        override fun toString(): String = "Local($status${selected?.let { " $it" } ?: ""})"
    }

    /**
     * The call names a method of an object type the project holds, through a value, `SELF` or the type name, and
     * [resolution] binds it among that type's methods and its supertypes' with the types of the actuals. A status other
     * than [ProjectMethodCallResolution.Status.RESOLVED] binds no method that Oracle runs.
     */
    public class Method(public val resolution: ProjectMethodCallResolution) : CallBinding {
        override fun equals(other: Any?): Boolean = other is Method && resolution == other.resolution

        override fun hashCode(): Int = resolution.hashCode()

        override fun toString(): String = "Method($resolution)"
    }

    /**
     * The call was neither sent to the project nor resolved as a call of the file's subprograms; [reason] says why.
     * [actualTypes] holds the type the analysis gives each written actual, in order, as it narrows a call it sends to the
     * project ([ProjectArgumentType.unknown] for an actual it cannot type); it is empty when the call has no modeled
     * actuals. A caller that resolves the call by other means can narrow its candidates with them
     * ([ProjectSnapshot.narrowCall]).
     */
    public class KeptLocal @JvmOverloads constructor(public val reason: CallKeptLocalReason, actualTypes: List<ProjectArgumentType> = emptyList()) : CallBinding {
        public val actualTypes: List<ProjectArgumentType> = actualTypes.toList()

        override fun equals(other: Any?): Boolean = other is KeptLocal && reason == other.reason && actualTypes == other.actualTypes

        override fun hashCode(): Int = reason.hashCode() * 31 + actualTypes.hashCode()

        override fun toString(): String = "KeptLocal($reason)"
    }

    /** No evidence: the file was not analyzed, or the node is not the name of a call the analysis covers. */
    public class Unavailable(public val reason: Unavailability) : CallBinding {
        override fun equals(other: Any?): Boolean = other is Unavailable && reason == other.reason

        override fun hashCode(): Int = reason.hashCode()

        override fun toString(): String = "Unavailable($reason)"
    }
}

/** The local resolution of a call of the file's subprograms. */
@ZpaExperimentalApi
public enum class LocalCallStatus {
    /**
     * One candidate receives the call (it may still have bindings whose types are not known), or several do, each
     * proven to, and Oracle prefers the selected one.
     */
    RESOLVED,

    /** The one candidate that fits is a static method, called on the instance: Oracle selects it and rejects the call. */
    STATIC_ON_INSTANCE,

    /** The one candidate that fits is a member method, called from a static method, which has no instance: Oracle rejects it. */
    MEMBER_FROM_STATIC,

    /** Several candidates fit the call and nothing tells which Oracle binds. */
    AMBIGUOUS,

    /** No candidate fits the call by number, names and modes of its actuals. */
    NO_APPLICABLE_CANDIDATE,

    /** Some candidate fits the call structurally, and each of them has an actual of a type it is proven not to accept. */
    NO_COMPATIBLE_CANDIDATE,

    /** A positional actual follows a named one, or a name is repeated: no candidate is evaluated. */
    INVALID_NOTATION,

    /**
     * The set was found through text the analysis cannot see (a `${'$'}IF`, a substitution) or a lookup it cannot complete:
     * a hidden subprogram may join it. [CallBinding.Local.candidates] lists the subprograms of the set the file shows.
     */
    INCOMPLETE
}

/** Why a call was neither sent to the project nor resolved as a call of the file's subprograms. */
@ZpaExperimentalApi
public enum class CallKeptLocalReason {
    /**
     * A declaration of the file takes the first segment, and the whole name is not a subprogram set of the file: an
     * element of a local collection (`v(1)`), a method of a local value (`o.m(x)`), or a name the local resolution
     * rejects.
     */
    LOCAL_CAPTURE,

    /** Text the analysis cannot see (a `${'$'}IF`, a substitution), or a lookup it cannot complete, may hide a declaration of the first segment. */
    INCOMPLETE,

    /** The first segment's outcome, or the call's form (a later argument list with several actuals, `f(1)(2, 3)`), is not modeled. */
    UNSUPPORTED,

    /**
     * In SQL, a relation of the statement (a table, view or alias) takes the first segment: `alias.column.method(x)`, or
     * `alias.m(x)` when the project has no function of that name (a method of the rows of an object table).
     */
    SQL_RELATION,

    /**
     * In SQL, `alias.m(x)` where the project also has a function `alias.m`: Oracle calls the method of the rows when the
     * relation is an object table, and the package's function otherwise. Which one the relation is, is not known.
     */
    SQL_RELATION_OR_PROJECT,

    /**
     * In SQL, the name binds functions of the file that are not stored: declared in a subprogram or block, or private to
     * a package body. Oracle rejects the statement (PLS-00231). Not a binding.
     */
    NOT_CALLABLE_IN_SQL
}
