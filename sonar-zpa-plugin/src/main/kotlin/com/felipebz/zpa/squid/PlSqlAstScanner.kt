//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.squid

import com.felipebz.zpa.PlSqlChecks
import com.felipebz.zpa.api.PlSqlFile
import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.api.checks.PlSqlVisitor
import com.felipebz.zpa.checks.IssueLocation
import com.felipebz.zpa.highlight.PlSqlHighlighterVisitor
import com.felipebz.zpa.metadata.FormsMetadata
import com.felipebz.zpa.metrics.CpdVisitor
import com.felipebz.zpa.project.FileId
import com.felipebz.zpa.project.ProjectAnalysisContext
import com.felipebz.zpa.rules.SonarQubeRuleKeyAdapter
import com.felipebz.zpa.symbols.MappedObject
import com.felipebz.zpa.symbols.ObjectLocationVisitor
import com.felipebz.zpa.symbols.SonarQubeSymbolTable
import org.sonar.api.batch.fs.InputFile
import org.sonar.api.batch.fs.TextRange
import org.sonar.api.batch.measure.Metric
import org.sonar.api.batch.sensor.SensorContext
import org.sonar.api.batch.sensor.issue.NewIssue
import org.sonar.api.batch.sensor.issue.NewIssueLocation
import org.sonar.api.issue.NoSonarFilter
import org.sonar.api.measures.CoreMetrics
import org.sonar.api.measures.FileLinesContextFactory
import java.io.Serializable
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

internal class PlSqlAstScanner(private val context: SensorContext,
                      checks: Collection<PlSqlVisitor>,
                      private val noSonarFilter: NoSonarFilter,
                      formsMetadata: FormsMetadata?,
                      isErrorRecoveryEnabled: Boolean,
                      private val fileLinesContextFactory: FileLinesContextFactory?,
                      projectAnalysisContext: ProjectAnalysisContext = ProjectAnalysisContext.NOT_PREPARED,
                      conditionalCompilation: ConditionalCompilationSettings = ConditionalCompilationSettings.NONE) {

    private val astScanner: AstScanner = AstScanner(
        checks, formsMetadata, isErrorRecoveryEnabled, context.fileSystem().encoding(), projectAnalysisContext, conditionalCompilation,
        highlightingPairs = true
    )

    private lateinit var plsqlChecks: PlSqlChecks

    constructor(context: SensorContext,
                checks: PlSqlChecks,
                noSonarFilter: NoSonarFilter,
                formsMetadata: FormsMetadata?,
                isErrorRecoveryEnabled: Boolean,
                fileLinesContextFactory: FileLinesContextFactory,
                projectAnalysisContext: ProjectAnalysisContext = ProjectAnalysisContext.NOT_PREPARED,
                conditionalCompilation: ConditionalCompilationSettings = ConditionalCompilationSettings.NONE) : this(
        context,
        checks.all(),
        noSonarFilter,
        formsMetadata,
        isErrorRecoveryEnabled,
        fileLinesContextFactory,
        projectAnalysisContext,
        conditionalCompilation
    ) {
        this.plsqlChecks = checks
    }

    private val mappedObjects = ConcurrentLinkedQueue<MappedObject>()

    internal fun objectLocations(): List<MappedObject> = mappedObjects.toList().sortedWith(
        compareBy<MappedObject>(
            { it.path.toString() },
            { it.firstLine },
            { it.lastLine },
            { it.objectType.toString() },
            { it.identifier }
        )
    )

    fun scanFile(inputFile: InputFile) {
        val plSqlFile = SonarQubePlSqlFile(inputFile)
        if (plSqlFile.type() == PlSqlFile.Type.MAIN) {
            scanMainFile(plSqlFile)
        } else {
            scanTestFile(plSqlFile)
        }
    }

    @OptIn(ZpaExperimentalApi::class)
    private fun scanMainFile(plSqlFile: SonarQubePlSqlFile) {
        val inputFile = plSqlFile.inputFile
        val highlighter = PlSqlHighlighterVisitor(context, inputFile)
        val cpd = CpdVisitor(context, inputFile)
        val resolutions = IssueResolutionVisitor(context, inputFile)
        val result = try {
            astScanner.scanFile(
                plSqlFile,
                listOf(ObjectLocationVisitor(plSqlFile, mappedObjects), highlighter, cpd, resolutions),
                FileId(inputFile.uri().toString())
            )
        } catch (e: Exception) {
            e.printStackTrace()
            throw e
        }

        noSonarFilter.noSonarInFile(inputFile, result.linesWithNoSonar)

        lock.withLock { // needed because SonarQube 7.6 save this data in a non thread-safe way
            highlighter.save()
            cpd.save()
            saveIssues(inputFile, result.issues)
            resolutions.save()

            val symbolSaver = SonarQubeSymbolTable(context, inputFile)
            symbolSaver.save(result.highlightingPairs)

            saveMetricOnFile(inputFile, CoreMetrics.STATEMENTS, result.numberOfStatements)
            saveMetricOnFile(inputFile, CoreMetrics.NCLOC, result.linesOfCode)
            saveMetricOnFile(inputFile, CoreMetrics.COMMENT_LINES, result.linesOfComments)
            saveMetricOnFile(inputFile, CoreMetrics.COMPLEXITY, result.complexity)
            saveMetricOnFile(inputFile, CoreMetrics.FUNCTIONS, result.numberOfFunctions)


            if (fileLinesContextFactory != null) {
                val fileLinesContext = fileLinesContextFactory.createFor(inputFile)
                for (line in result.executableLines) {
                    fileLinesContext.setIntValue(CoreMetrics.EXECUTABLE_LINES_DATA_KEY, line, 1)
                }
                fileLinesContext.save()
            }
        }
    }

    @OptIn(ZpaExperimentalApi::class)
    private fun scanTestFile(plSqlFile: SonarQubePlSqlFile) {
        val inputFile = plSqlFile.inputFile
        val highlighter = PlSqlHighlighterVisitor(context, inputFile)
        val resolutions = IssueResolutionVisitor(context, inputFile)
        val result = astScanner.scanFile(
            plSqlFile,
            listOf(ObjectLocationVisitor(plSqlFile, mappedObjects), highlighter, resolutions),
            FileId(inputFile.uri().toString())
        )

        noSonarFilter.noSonarInFile(inputFile, result.linesWithNoSonar)

        lock.withLock { // needed because SonarQube 7.6 save this data in a non thread-safe way
            highlighter.save()
            saveIssues(inputFile, result.issues)
            resolutions.save()

            val symbolTable = SonarQubeSymbolTable(context, inputFile)
            symbolTable.save(result.highlightingPairs)
        }
    }

    private fun saveIssues(inputFile: InputFile, issues: List<ZpaIssue>) {
        for (issue in issues) {
            val rule = plsqlChecks.ruleKey(issue.check) as SonarQubeRuleKeyAdapter

            val newIssue = context.newIssue().forRule(rule.ruleKey)

            val cost = issue.cost
            if (cost != null) {
                newIssue.gap(cost.toDouble())
            }

            newIssue.at(newLocation(inputFile, newIssue, issue.primaryLocation))

            for (secondaryLocation in issue.secondaryLocations) {
                newIssue.addLocation(newLocation(inputFile, newIssue, secondaryLocation))
            }

            newIssue.save()
        }
    }

    private fun <T : Serializable> saveMetricOnFile(inputFile: InputFile, metric: Metric<T>, value: T) {
        context.newMeasure<T>()
                .on(inputFile)
                .forMetric(metric)
                .withValue(value)
                .save()
    }

    private fun newLocation(inputFile: InputFile, issue: NewIssue, location: IssueLocation): NewIssueLocation {
        val newLocation = issue.newLocation().on(inputFile)
        if (location.startLine() != IssueLocation.UNDEFINED_LINE) {
            val range: TextRange = if (location.startLineOffset() == IssueLocation.UNDEFINED_OFFSET) {
                inputFile.selectLine(location.startLine())
            } else {
                inputFile.newRange(location.startLine(), location.startLineOffset(), location.endLine(),
                        location.endLineOffset())
            }
            newLocation.at(range)
        }

        newLocation.message(location.message())
        return newLocation
    }

    companion object {
        private val lock = ReentrantLock()
    }

}
