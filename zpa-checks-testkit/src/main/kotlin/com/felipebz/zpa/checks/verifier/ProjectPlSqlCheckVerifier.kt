//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.checks.verifier

import com.felipebz.zpa.api.PlSqlFile
import com.felipebz.zpa.api.checks.PlSqlCheck
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.project.ProjectExternalContext
import com.felipebz.zpa.metadata.FormsMetadata
import com.felipebz.zpa.parser.PlSqlParser
import com.felipebz.zpa.project.*
import com.felipebz.zpa.squid.AstScanner
import com.felipebz.zpa.squid.ConditionalCompilationSettings
import com.felipebz.zpa.squid.PlSqlConfiguration
import java.nio.charset.StandardCharsets
import java.nio.file.Path

/**
 * Verifies a check against a complete, in-memory project while preserving per-file findings: all the sources given to
 * [verify] are prepared before any of them is scanned. Expectations are written as for [PlSqlCheckVerifier]; the
 * details a fixture writes (message, columns, cost, secondary locations) are checked.
 */
public class ProjectPlSqlCheckVerifier private constructor() {

    public companion object {
        /**
         * [conditionalCompilation] applies to the preparation and to the scan alike. With [errorRecovery] off, a source
         * that does not parse fails.
         */
        @JvmStatic
        @JvmOverloads
        @OptIn(ZpaExperimentalApi::class)
        public fun verify(
            sources: Collection<ProjectTestSource>,
            check: PlSqlCheck,
            metadata: FormsMetadata? = null,
            conditionalCompilation: ConditionalCompilationSettings = ConditionalCompilationSettings.NONE,
            errorRecovery: Boolean = true
        ): Unit = verifyPrepared(sources, check, metadata, conditionalCompilation, errorRecovery, ProjectExternalContext.none())

        /** As [verify], with [externalContext] giving the preparation its metadata and each file's schema. */
        @JvmStatic
        @ZpaExperimentalApi
        public fun verifyWithExternalContext(sources: Collection<ProjectTestSource>, check: PlSqlCheck, externalContext: ProjectExternalContext): Unit =
            verifyPrepared(sources, check, null, ConditionalCompilationSettings.NONE, true, externalContext)

        @OptIn(ZpaExperimentalApi::class)
        private fun verifyPrepared(
            sources: Collection<ProjectTestSource>,
            check: PlSqlCheck,
            metadata: FormsMetadata?,
            conditionalCompilation: ConditionalCompilationSettings,
            errorRecovery: Boolean,
            externalContext: ProjectExternalContext
        ) {
            require(sources.isNotEmpty()) { "At least one project source is required" }
            require(sources.map { it.fileName }.distinct().size == sources.size) {
                "Project test sources must have unique file names"
            }

            val configuration = PlSqlConfiguration(StandardCharsets.UTF_8, errorRecovery, conditionalCompilation)
            if (!errorRecovery) {
                val parser = PlSqlParser.create(configuration)
                sources.forEach { parser.parse(it.contents) }
            }
            val projectSources = sources.map { source ->
                ProjectSource(FileId(source.fileName)) { source.contents }
            }
            val preparation = ProjectIndexPreparation.withSchemas(ProjectDeclarationExtractor(configuration), externalContext)
                .prepare(projectSources, concurrent = false)
            val scanner = AstScanner(
                checks = emptyList(),
                formsMetadata = metadata,
                isErrorRecoveryEnabled = errorRecovery,
                charset = StandardCharsets.UTF_8,
                projectAnalysisContext = ProjectAnalysisContext.prepared(preparation),
                conditionalCompilation = conditionalCompilation
            )

            sources.forEach { source ->
                val file = FixtureFile(source.fileName, source.contents)
                val expectations = PlSqlCheckVerifier()
                // A rule check of the scan, so that it also visits the dynamic SQL texts when it opts in.
                scanner.scanFile(file, listOf(expectations), FileId(source.fileName), metadata, listOf(check))
                IssueAssertions.assertIssues(expectations.expectedIssues, check.issues(), source.fileName)
            }
        }
    }

    private class FixtureFile(
        private val name: String,
        private val source: String
    ) : PlSqlFile {
        override fun contents() = source
        override fun fileName() = name
        override fun path(): Path = Path.of(name)
        override fun type() = PlSqlFile.Type.MAIN
    }
}
