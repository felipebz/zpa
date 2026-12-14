//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.checks

import com.felipebz.flr.api.AstNode
import com.felipebz.flr.api.Token

public abstract class IssueLocation private constructor(private val message: String) {

    public fun message(): String = message

    public abstract fun startLine(): Int

    public abstract fun startLineOffset(): Int

    public abstract fun endLine(): Int

    public abstract fun endLineOffset(): Int

    /** The first and last tokens of a precise location; null for a line or file location. */
    @get:JvmSynthetic internal open val firstToken: Token? get() = null
    @get:JvmSynthetic internal open val lastToken: Token? get() = null

    private class PreciseIssueLocation : IssueLocation {

        override val firstToken: Token
        override val lastToken: Token

        constructor(node: AstNode, message: String) : super(message) {
            this.firstToken = node.token
            this.lastToken = node.lastToken
        }

        constructor(startNode: AstNode, endNode: AstNode, message: String) : super(message) {
            this.firstToken = startNode.token
            this.lastToken = endNode.lastToken
        }

        override fun startLine() = firstToken.line

        override fun startLineOffset() = firstToken.column

        override fun endLine() = lastToken.endLine

        override fun endLineOffset() = lastToken.endColumn

    }

    private class RangeIssueLocation(
        message: String,
        private val startLine: Int,
        private val startLineOffset: Int,
        private val endLine: Int,
        private val endLineOffset: Int
    ) : IssueLocation(message) {

        override fun startLine() = startLine

        override fun startLineOffset() = startLineOffset

        override fun endLine() = endLine

        override fun endLineOffset() = endLineOffset

    }

    private class LineLevelIssueLocation(message: String, private val lineNumber: Int) : IssueLocation(message) {

        override fun startLine() = lineNumber

        override fun startLineOffset() = UNDEFINED_OFFSET

        override fun endLine() = lineNumber

        override fun endLineOffset() = UNDEFINED_OFFSET

    }

    private class FileLevelIssueLocation(message: String) : IssueLocation(message) {

        override fun startLine() = UNDEFINED_LINE

        override fun startLineOffset() = UNDEFINED_OFFSET

        override fun endLine() = UNDEFINED_LINE

        override fun endLineOffset() = UNDEFINED_OFFSET

    }

    public companion object {

        public const val UNDEFINED_OFFSET: Int = -1

        public const val UNDEFINED_LINE: Int = 0

        public fun atFileLevel(message: String): IssueLocation =
            FileLevelIssueLocation(message)

        public fun atLineLevel(message: String, lineNumber: Int): IssueLocation =
            LineLevelIssueLocation(message, lineNumber)

        public fun preciseLocation(startNode: AstNode, endNode: AstNode, message: String): IssueLocation =
            PreciseIssueLocation(startNode, endNode, message)

        public fun preciseLocation(startNode: AstNode, message: String): IssueLocation =
            PreciseIssueLocation(startNode, message)

        /** A location given by its range in the scanned file. */
        @JvmSynthetic
        internal fun range(message: String, startLine: Int, startLineOffset: Int, endLine: Int, endLineOffset: Int): IssueLocation =
            RangeIssueLocation(message, startLine, startLineOffset, endLine, endLineOffset)
    }
}
