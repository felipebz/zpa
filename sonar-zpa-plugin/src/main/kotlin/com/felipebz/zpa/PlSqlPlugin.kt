//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa

import com.felipebz.zpa.log.SonarQubeLoggers
import com.felipebz.zpa.symbols.ObjectLocator
import com.felipebz.zpa.utils.log.Loggers
import com.felipebz.zpa.utplsql.UtPlSqlSensor
import org.sonar.api.Plugin
import org.sonar.api.PropertyType
import org.sonar.api.config.PropertyDefinition

public class PlSqlPlugin : Plugin {

    override fun define(context: Plugin.Context) {
        Loggers.factory = SonarQubeLoggers()

        context.addExtensions(
            PropertyDefinition.builder(FILE_SUFFIXES_KEY)
                .deprecatedKey(OLD_FILE_SUFFIXES_KEY)
                .name("File Suffixes")
                .description("Comma-separated list of suffixes of PL/SQL files to analyze.")
                .category(DEFAULT_CATEGORY)
                .subCategory(GENERAL)
                .onConfigScopes(PropertyDefinition.ConfigScope.PROJECT)
                .defaultValue("sql,pkg,pks,pkb")
                .multiValues(true)
                .build(),
            PropertyDefinition.builder(FORMS_METADATA_KEY)
                .name("Oracle Forms metadata file")
                .description("Path to the JSON file with the Oracle Forms metadata.")
                .category(DEFAULT_CATEGORY)
                .subCategory(GENERAL)
                .onConfigScopes(PropertyDefinition.ConfigScope.PROJECT)
                .build(),
            PropertyDefinition.builder(ERROR_RECOVERY_KEY)
                .name("Parse error recovery")
                .description("Defines mode for error handling of parsing errors. 'False' (strict) breaks after an error or 'True' (tolerant, default) continues.")
                .category(DEFAULT_CATEGORY)
                .subCategory(GENERAL)
                .onConfigScopes(PropertyDefinition.ConfigScope.PROJECT)
                .type(PropertyType.BOOLEAN)
                .defaultValue("true")
                .build(),
            PropertyDefinition.builder(CONCURRENT_EXECUTION_KEY)
                .name("Enable concurrent execution")
                .description("Enable concurrent analysis of files.")
                .category(DEFAULT_CATEGORY)
                .subCategory(GENERAL)
                .onConfigScopes(PropertyDefinition.ConfigScope.PROJECT)
                .type(PropertyType.BOOLEAN)
                .defaultValue("true")
                .build(),
            PropertyDefinition.builder(CCFLAGS_KEY)
                .name("Conditional compilation flags")
                .description("PLSQL_CCFLAGS used to compile the code, e.g. 'debug:TRUE, level:2'. When this or the database " +
                    "version is set, \$IF conditions are evaluated as Oracle does; otherwise they are not evaluated.")
                .category(DEFAULT_CATEGORY)
                .subCategory(GENERAL)
                .onConfigScopes(PropertyDefinition.ConfigScope.PROJECT)
                .build(),
            PropertyDefinition.builder(SCHEMA_PATHS_KEY)
                .name("Schema paths")
                .description("The schema each source file compiles in, by path: comma-separated pattern=SCHEMA pairs, e.g. " +
                    "'source/**=APP,test/**=APP_TEST'. Patterns are globs relative to the project base directory; the first " +
                    "that matches a file wins. Units created without an owner get that schema, and names qualified by it reach them.")
                .category(DEFAULT_CATEGORY)
                .subCategory(GENERAL)
                .onConfigScopes(PropertyDefinition.ConfigScope.PROJECT)
                .build(),
            PropertyDefinition.builder(DATABASE_VERSION_KEY)
                .name("Target database version")
                .description("Database version the code is compiled for (DBMS_DB_VERSION), e.g. '19' or '12.2'. " +
                    "When Oracle metadata is configured (sonar.zpa.oracle.url) and this property is unset, the database's version is used.")
                .category(DEFAULT_CATEGORY)
                .subCategory(GENERAL)
                .onConfigScopes(PropertyDefinition.ConfigScope.PROJECT)
                .build(),

            PlSql::class.java,
            PlSqlProfile::class.java,
            PlSqlSquidSensor::class.java,
            PlSqlRuleRepository::class.java,
            ObjectLocator::class.java,
        )

        addUtPlSqlExtensions(context)
    }

    private fun addUtPlSqlExtensions(context: Plugin.Context) {
        context.addExtensions(
            PropertyDefinition.builder(UtPlSqlSensor.TEST_REPORT_PATH_KEY)
                .name("Path to the utPLSQL test report(s)")
                .description("Paths (absolute or relative) to report files with utPLSQL test execution data.")
                .category(DEFAULT_CATEGORY)
                .subCategory(TEST_AND_COVERAGE)
                .onConfigScopes(PropertyDefinition.ConfigScope.PROJECT)
                .defaultValue(UtPlSqlSensor.DEFAULT_TEST_REPORT_PATH)
                .multiValues(true)
                .build(),
            PropertyDefinition.builder(UtPlSqlSensor.COVERAGE_REPORT_PATH_KEY)
                .name("Path to the utPLSQL coverage report(s)")
                .description("Paths (absolute or relative) to report files with utPLSQL coverage data.")
                .category(DEFAULT_CATEGORY)
                .subCategory(TEST_AND_COVERAGE)
                .onConfigScopes(PropertyDefinition.ConfigScope.PROJECT)
                .defaultValue(UtPlSqlSensor.DEFAULT_COVERAGE_REPORT_PATH)
                .multiValues(true)
                .build(),

            UtPlSqlSensor::class.java,
        )
    }

    internal companion object {
        private const val DEFAULT_CATEGORY = "ZPA"
        private const val GENERAL = "General"
        private const val TEST_AND_COVERAGE = "Tests and Coverage"
        internal const val FILE_SUFFIXES_KEY = "sonar.plsqlopen.file.suffixes"
        internal const val OLD_FILE_SUFFIXES_KEY = "sonar.zpa.file.suffixes"
        internal const val FORMS_METADATA_KEY = "sonar.zpa.forms.metadata"
        internal const val ERROR_RECOVERY_KEY = "sonar.zpa.errorRecoveryEnabled"
        internal const val CONCURRENT_EXECUTION_KEY = "sonar.zpa.concurrentExecution"
        internal const val CCFLAGS_KEY = "sonar.zpa.ccflags"
        internal const val DATABASE_VERSION_KEY = "sonar.zpa.databaseVersion"
        internal const val SCHEMA_PATHS_KEY = "sonar.zpa.schemaPaths"
    }

}
