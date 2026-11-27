//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.semantics

import com.felipebz.flr.api.AstNode
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import java.net.URI

/**
 * Which declaration a declaration hides, as the local name resolution of its file decides it.
 *
 * Only [HidesNothing] is a proven absence; [Unknown] is never one.
 */
@ZpaExperimentalApi
public sealed interface HidingEvidence {
    /** The declaration hides [hidden]: the outermost one of the same name visible where it is written. */
    public class Hides(public val hidden: HiddenDeclaration) : HidingEvidence {
        override fun toString(): String = "Hides($hidden)"
    }

    /** Proven: no enclosing region visible where the declaration is written declares the name, and every one is complete. */
    public object HidesNothing : HidingEvidence {
        override fun toString(): String = "HidesNothing"
    }

    /** Neither a hidden declaration nor a proven absence; [reasons] says what the analysis could not see. */
    public class Unknown(reasons: Set<Uncertainty>) : HidingEvidence {
        public val reasons: Set<Uncertainty> = reasons.toSet()

        override fun equals(other: Any?): Boolean = other is Unknown && reasons == other.reasons

        override fun hashCode(): Int = reasons.hashCode()

        override fun toString(): String = "Unknown$reasons"
    }

    /** No evidence at all: see [reason]. A check reports nothing for such a declaration. */
    public class Unavailable(public val reason: Unavailability) : HidingEvidence {
        override fun equals(other: Any?): Boolean = other is Unavailable && reason == other.reason

        override fun hashCode(): Int = reason.hashCode()

        override fun toString(): String = "Unavailable($reason)"
    }
}

/**
 * Where a hidden declaration is: its name's [line] and [column], with its name [node] when it is in the same file, or
 * the other project file that holds it (a package specification). [fileId] is that file's project identity as the
 * runner gave it (a URI, a path, or a name); [fileName] is its last path segment, the same on every machine.
 */
@ZpaExperimentalApi
public class HiddenDeclaration(public val line: Int, public val column: Int, public val fileId: String?, public val node: AstNode?) {
    /** The file name of [fileId], without the scheme and the directories of a URI or a path; null in the same file. */
    public val fileName: String? = fileId?.let(::lastSegment)

    override fun toString(): String = (fileId?.let { "$it:" } ?: "") + "$line:$column"

    private companion object {
        /** A scheme such as `file:` (two letters at least, so a Windows drive like `C:` is a path). */
        val SCHEME = Regex("^[A-Za-z][A-Za-z0-9+.-]+:")

        fun lastSegment(id: String): String {
            val path = if (SCHEME.containsMatchIn(id)) runCatching { URI(id).path }.getOrNull() ?: id else id
            return path.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
        }
    }
}
