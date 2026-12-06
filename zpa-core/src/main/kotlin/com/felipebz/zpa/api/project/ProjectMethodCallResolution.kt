//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.project.immutableList
import java.util.*

/** The kind of a method of an object type. */
@ZpaExperimentalApi
public enum class ProjectTypeMethodKind { MEMBER, STATIC, CONSTRUCTOR, MAP, ORDER }

/**
 * One method an object type's specification declares. [declaringType] and [ordinal] identify it: it is the
 * [ordinal]-th (zero-based) of [ProjectStandaloneTypeView.methods] of that type, so two views of one method are equal.
 */
@ZpaExperimentalApi
public interface ProjectTypeMethodView {
    public val declaringType: ProjectDeclarationId
    public val ordinal: Int
    public val name: ProjectIdentifier
    public val methodKind: ProjectTypeMethodKind

    /** True for a function and a constructor, false for a procedure. */
    public val isFunction: Boolean

    /** The formals in declaration order, an explicit `SELF` excluded; their ordinals count from 1 without it. */
    public val parameters: List<ProjectParameterView>

    /** The RETURN type of a function; empty for a procedure, a constructor and a function returning `SELF AS RESULT`. */
    public val returnType: Optional<ProjectTypeReference>
    public val sourceRange: ProjectSourceRange
}

/**
 * The binding of a method call through a value, `SELF` or the type name to the methods of an object type the project
 * holds. The candidates are the methods of that name of [declaredType] and its supertypes, the nearest type's first,
 * a supertype's method that a nearer one overrides left out; the declared type decides, not the type of the value at
 * run time. Several applicable methods are told apart by the actuals' types as package calls are; across types, a
 * nearer type's method whose formals are of the actuals' type groups wins over a farther one's.
 */
@ZpaExperimentalApi
public class ProjectMethodCallResolution internal constructor(
    public val status: Status,
    public val receiver: Receiver,
    /** The declared type of the receiver: the value's type, the type of the body for `SELF`, or the type named. */
    public val declaredType: ProjectStandaloneTypeView,
    candidates: List<Candidate>,
    private val selectedCandidate: Candidate?,
    /** False when a type of the chain is outside the project, altered or not fully extracted: a hidden method may exist. */
    public val isComplete: Boolean
) {
    public enum class Status {
        RESOLVED,

        /** Several methods apply and each actual binds to formals of the same type in all of them (PLS-00307). */
        AMBIGUOUS,

        /** Several methods apply, their formals differ in type, and the actuals' known types do not tell which Oracle binds. */
        SEVERAL_APPLICABLE,

        /** No method applies. */
        NO_APPLICABLE_CANDIDATE,

        /** The methods that fit the call's notation each have an actual proven incompatible with its formal (PLS-00306). */
        NO_COMPATIBLE_CANDIDATE,

        /** Every method is of the other kind: a procedure used as a function, or the reverse (PLS-00222, PLS-00221). */
        WRONG_KIND,

        /** The method the call binds is a static method, called through a value or `SELF`: Oracle rejects the call (PLS-00587). */
        STATIC_ON_INSTANCE,

        /** The method the call binds is a member method, called through the type name: Oracle rejects the call. */
        MEMBER_ON_TYPE,

        /** The set is incomplete and the call does not bind exactly one method: nothing is proven. */
        UNDECIDED,

        /** A positional actual follows a named one, or a label repeats. */
        INVALID_NOTATION
    }

    /** How the call names its receiver. */
    public enum class Receiver {
        /** `v.m(…)`: a value of the type. */
        VALUE,

        /** `self.m(…)`, `SELF` written: the methods of the type and of all its supertypes. */
        SELF,

        /**
         * `m(…)` written alone in a member method of a type body: only the methods the body's own type declares. A
         * supertype's method is not reached this way, even when no method of the type fits the actuals.
         */
        ALONE,

        /** `t.m(…)`: the type name; only static methods are considered. */
        TYPE_NAME
    }

    /** One method of the set, with the type declaring it and whether the call's actuals fit its formals. */
    public class Candidate internal constructor(
        public val type: ProjectStandaloneTypeView,
        public val method: ProjectTypeMethodView,
        public val applicability: ProjectCallCandidate.Applicability
    ) {
        override fun equals(other: Any?): Boolean =
            other is Candidate && method == other.method && applicability == other.applicability

        override fun hashCode(): Int = method.hashCode() * 31 + applicability.hashCode()

        override fun toString(): String = "${type.qualifiedName}.${method.name}#${method.ordinal} $applicability"
    }

    public val candidates: List<Candidate> = immutableList(candidates)

    /** The method the call binds: present for [Status.RESOLVED], [Status.STATIC_ON_INSTANCE] and [Status.MEMBER_ON_TYPE]. */
    public val selected: Optional<Candidate> get() = Optional.ofNullable(selectedCandidate)

    override fun equals(other: Any?): Boolean = other is ProjectMethodCallResolution && status == other.status &&
        receiver == other.receiver && declaredType.id == other.declaredType.id && candidates == other.candidates &&
        selectedCandidate == other.selectedCandidate && isComplete == other.isComplete

    override fun hashCode(): Int = Objects.hash(status, receiver, declaredType.id, candidates, selectedCandidate, isComplete)

    override fun toString(): String = "$receiver $status" + (selectedCandidate?.let { " $it" } ?: "") + (if (isComplete) "" else " (incomplete)")
}

/** The written actuals of a method call: their notation, and the type of each in written order when known. */
@OptIn(ZpaExperimentalApi::class)
internal class ProjectMethodCallActuals(val arguments: com.felipebz.zpa.project.ProjectCallArguments, val types: List<ProjectArgumentType>?)
