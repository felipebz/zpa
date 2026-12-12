//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi
import com.felipebz.zpa.project.*
import com.felipebz.zpa.squid.DatabaseVersion
import java.util.*
import com.felipebz.zpa.project.ProjectCallKind as InternalCallKind

/**
 * Immutable metadata facade retaining the existing authoritative preparation result/index.
 * Safe to retain after preparation: no input, reader, full source text, extractor, parser,
 * AST or file-local semantic state is reachable through this snapshot. Public lists are
 * runtime-unmodifiable, including from Java, and metadata reads never reacquire sources.
 */
@ZpaExperimentalApi
public class ProjectSnapshot private constructor(
    private val preparationResult: ProjectIndexPreparationResult,
    public val preparationState: ProjectPreparationState,
    // Copied once into exact-size immutable lists; a snapshot derived by [preferring] passes those copies, which are kept as they are.
    failures: List<ProjectPreparationFailure>,
    fileIds: List<String>,
    // Plain identity token for declaration IDs; it holds no reference back to this snapshot.
    private val scope: ProjectSnapshotScope = ProjectSnapshotScope.issue(),
    private val synonymScope: ProjectSynonymScope? = null,
    /** What a written `json` names in the lookups of this snapshot. */
    @get:JvmSynthetic internal val jsonTypeName: JsonTypeName = JsonTypeName.UNDECIDED
) {
    /**
     * This snapshot as seen from a unit compiling in [schema]: every lookup of the returned snapshot reads an
     * unqualified name in that schema first, as Oracle and the analysis do. Among the declarations a lookup matches,
     * those whose effective schema (written owner, else the file's mapped schema, else the default compilation schema)
     * is [schema] are the only candidates when there are some; otherwise every match stays one, as a synonym may lead
     * there. Pass the schema of the unit the name is written in: `ProjectExternalContext.compilationSchema(unitName,
     * fileId)`. The returned snapshot issues the same declaration IDs; a null [schema] returns this snapshot.
     */
    public fun preferring(schema: ProjectIdentifier?): ProjectSnapshot {
        if (schema == null) return this
        val index = preparationResult.index.preferring(schema.identifier)
        if (index === preparationResult.index && synonymScope == null) return this
        return ProjectSnapshot(preparationResult.withIndex(index), preparationState, failures, fileIds, scope, jsonTypeName = jsonTypeName)
    }

    /**
     * As [preferring], and the call, package value and type lookups of the returned snapshot ([findCallCandidates],
     * [resolveCall], [resolvePackageValue], [resolveNamedType], and the walks of [describeType]) read the first segment
     * of a written name through the synonyms of [metadata] as Oracle does from [schema]: an object of [schema] (in the
     * project or in [metadata]) first, then a private synonym of [schema], then a public synonym when [schema] is
     * complete in [metadata]. A synonym of a synonym is followed; the name is then looked up as the target followed by
     * the rest of the written name, and each result lists the synonyms in its `synonyms`. A synonym over a database
     * link, or one that resolves to itself, leads to no project declaration. The `CREATE SYNONYM` statements of the
     * project's sources are read with those of [metadata], and come before them for the same owner and name. Without a
     * [schema], or with neither metadata (an empty [ProjectExternalMetadata.origin]) nor a synonym, this is [preferring].
     */
    public fun preferring(schema: ProjectIdentifier?, metadata: ProjectExternalMetadata): ProjectSnapshot {
        val objects = objects(metadata)
        if (schema == null || !metadata.origin.isPresent && !objects.hasWrittenSynonyms) return preferring(schema)
        val index = preparationResult.index.preferring(schema.identifier)
        return ProjectSnapshot(preparationResult.withIndex(index), preparationState, failures, fileIds, scope, ProjectSynonymScope(objects, schema), jsonTypeName)
    }

    /** The schema objects, synonyms and relations of [metadata] and of the project's sources ([SchemaObjects]). */
    @JvmSynthetic
    internal fun objects(metadata: ProjectExternalMetadata) =
        SchemaObjects(metadata, preparationResult.index.synonymsByOwnerAndName, preparationResult.index.sourceRelations.byName)

    @JvmSynthetic
    internal fun forDatabaseVersion(version: DatabaseVersion?): ProjectSnapshot {
        val reading = JsonTypeName.of(version)
        if (reading == jsonTypeName) return this
        return ProjectSnapshot(preparationResult, preparationState, failures, fileIds, scope, synonymScope, reading)
    }

    @JvmSynthetic
    internal fun namesSchemaJson(name: QualifiedName): Boolean {
        if (jsonTypeName == JsonTypeName.PREDEFINED || preparationState == ProjectPreparationState.NOT_PREPARED) return false
        val segment = name.segments.singleOrNull() ?: return false
        if (segment.quoted || segment.lookupName != "JSON") return false
        return resolveNamedType(ProjectQualifiedName.wrap(name), null).status == ProjectNamedTypeResolution.Status.RESOLVED
    }

    private fun synonymReading(name: ProjectQualifiedName, asCall: Boolean = false): SynonymReading? =
        synonymScope?.takeIf { preparationState != ProjectPreparationState.NOT_PREPARED }
            ?.let { ProjectSynonymNames.read(preparationResult.index, it, name.name, asCall) }

    /**
     * The names of the standalone procedures and functions whose heading was identified in a project file but produced
     * no declaration (for example a heading the extractor could not read completely). They are never call candidates,
     * but they show that the name exists: a client tracking which files use a name must treat their appearance or
     * disappearance as a change of that name. Empty for an unprepared snapshot.
     */
    public val omittedStandaloneCallables: Set<ProjectQualifiedName>
        get() = Collections.unmodifiableSet(preparationResult.index.omittedStandaloneCallables.mapTo(LinkedHashSet()) { ProjectQualifiedName.wrap(it) })

    public val attemptedFileCount: Int get() = preparationResult.attemptedFileCount

    /** Sources whose read/extraction completed, not a syntactic or coverage guarantee. */
    public val successfulFileCount: Int get() = preparationResult.successfulFileCount

    /** Runtime-unmodifiable failure summaries in deterministic file-identity order. */
    public val failures: List<ProjectPreparationFailure> = immutableList(failures)

    /**
     * All attempted source identities, including failed sources, in existing index order.
     * IDs are opaque; ordering is deterministic presentation order, not semantic ranking.
     */
    public val fileIds: List<String> = immutableList(fileIds)

    /**
     * All known declaration occurrences in deterministic index order (file ID, then source
     * position), including duplicates and without semantic ranking. Of the creations of one object in one file, only
     * those the file leaves in the database are held (see [findDeclarations]). Known facts are returned
     * even when preparation had failures; consult [preparationState]. Each call
     * creates fresh views; compare them through [ProjectDeclarationView.id].
     */
    public val declarations: List<ProjectDeclarationView>
        get() {
            if (preparationState == ProjectPreparationState.NOT_PREPARED) {
                return Collections.emptyList()
            }
            return ProjectSnapshotDeclarations.views(scope, preparationResult.index.occurrences)
        }

    /**
     * Known declarations of exactly the opaque file ID, in per-file order. An ID that names no
     * prepared file (including blank IDs) yields an empty inventory, never another namespace's
     * declarations. Status reflects project-wide preparation failures, not only this file's.
     */
    public fun declarationsFor(fileId: String): ProjectInventory<ProjectDeclarationView> =
        inventory(ProjectSnapshotDeclarations.occurrencesFor(preparationResult.index, fileId))

    /**
     * Whether an `ALTER TYPE` of the project adds, drops or modifies an attribute of a type named [name], matched by its
     * last segment as the analysis does (the schema of an unqualified name is unknown). The added attributes are not
     * extracted: the type's [ProjectStandaloneTypeView.attributes] are those of its `CREATE TYPE`.
     */
    public fun isAttributeListAltered(name: ProjectQualifiedName): Boolean =
        preparationState != ProjectPreparationState.NOT_PREPARED && preparationResult.index.alteredTypes.attributesOf(name.name)

    /**
     * Exact structured-name matches using existing index name semantics. This is inventory,
     * not resolution: duplicates are kept, nothing is ranked, no scope/schema is inferred. Creations of one file are
     * not duplicates when the file's statements decide between them, as Oracle runs them in order: of several
     * `CREATE OR REPLACE` of an object the last is held; a plain `CREATE` of a name already taken fails and the earlier
     * creation is held; after a `DROP` the next creation is the one, and with none the file holds none; replacing or
     * dropping a type while a type or table created in the file between them depends on it fails unless `FORCE`
     * is written. Creations in different files are all held.
     */
    public fun findDeclarations(name: ProjectQualifiedName): ProjectInventory<ProjectDeclarationView> =
        inventory(preparationResult.index.findOccurrences(name.name))

    /**
     * Resolves a structured type name using the existing project rules, without package context.
     * One-segment names use the standalone namespace; qualified names use their own prefix.
     * Not a datatype resolver: builtins, subtype bases, anchors and `REF` are not interpreted.
     */
    public fun resolveNamedType(name: ProjectQualifiedName): ProjectNamedTypeResolution = resolveNamedType(name, null)

    /**
     * As [resolveNamedType], with explicit package context used only for one-segment names.
     * A qualified [name] overrides [packageOwner]. A one-segment name resolves to the package's own type; when the
     * package has none, it reaches standalone types only if the project holds exactly one specification of the package
     * and its member names prove the name undeclared, as the analysis does. A candidate's
     * [ProjectDeclarationView.kind] tells a package type from a standalone one.
     */
    public fun resolveNamedType(name: ProjectQualifiedName, packageOwner: ProjectQualifiedName?): ProjectNamedTypeResolution {
        if (preparationState == ProjectPreparationState.NOT_PREPARED) {
            return ProjectNamedTypeResolution.notPrepared(name, packageOwner)
        }
        val reading = if (name.name.segments.size > 1 || packageOwner == null) synonymReading(name) else null
        val occurrences = if (reading != null && reading.target == null) emptyList()
        else ProjectTypeNameLookup.typeOccurrences(preparationResult.index, reading?.name ?: name.name, packageOwner?.name)
        val candidates = ProjectSnapshotDeclarations.views(scope, occurrences).map { it as ProjectTypeDeclarationView }
        return ProjectNamedTypeResolution.of(name, packageOwner, candidates, failures, reading?.synonyms.orEmpty())
    }

    /**
     * Bounded description of a type [name]: follows package subtype aliases only and classifies recognized built-in
     * names, using the lookup rules of [resolveNamedType]. [packageOwner] has the same meaning as there (one-segment
     * names use it, reaching standalone types only where the package proves the name undeclared, or the standalone
     * namespace when null; qualified names use their own prefix; no schema inference); pass the owner of the declaration
     * that contains the name, not a guess from file paths. A name has no source range, so
     * [ProjectTypeDescription.terminalReference] is empty when the query stops at the initial name.
     */
    public fun describeType(name: ProjectQualifiedName, packageOwner: ProjectQualifiedName?): ProjectTypeDescription =
        ProjectTypeDescriber.describe(this, name, null, packageOwner)

    /**
     * As the name overload for a retained [reference] (a field, element, subtype base, return or value type), keeping
     * the distinction between named, anchored and `REF` references. Supported source-backed `%TYPE` anchors are
     * followed through package values, and through the fields an anchor names after a package value
     * (`p.g_rec.f%TYPE`, or `g_rec.f%TYPE` in the specification or body of `p`, under the same scope rules as a
     * one-segment name): each field is selected from the record or object type the value's type reaches, also when
     * the field is itself a record. A field that type does not have stops with
     * [ProjectTypeDescription.AnchorStop.FIELD_NOT_FOUND]; a field path that reaches a `%ROWTYPE` stops at that anchor
     * with the remaining fields in [ProjectTypeDescription.fieldPath]. Other anchors stop with
     * [ProjectTypeDescription.Status.ANCHORED_REFERENCE] (including every `%ROWTYPE`) or
     * [ProjectTypeDescription.Status.UNRESOLVED_VALUE], and `REF` stops with
     * [ProjectTypeDescription.Status.REF_REFERENCE], even when the name matches a project type. [packageOwner] should
     * be the owner of the declaration holding the reference. For a reference retained by a subprogram of a package
     * body, the declarations of the body's own level count as the specification's members do: one named like the
     * first segment and declared before the subprogram captures it, one declared later makes Oracle reject it, and
     * the anchor stops at the enclosing scope when the body's names are not known for it (unidentified text, or a
     * declaration of the name under conditional compilation the configured settings do not decide).
     */
    public fun describeType(reference: ProjectTypeReference, packageOwner: ProjectQualifiedName?): ProjectTypeDescription =
        ProjectTypeDescriber.describe(this, reference.name, reference, packageOwner)

    /**
     * Describes a caller-written `%TYPE`/`%ROWTYPE` [anchor] (one not retained by the index: an anonymous block, a
     * package body, a local declaration) with the same walk as [describeType] for retained references.
     *
     * Precondition, owned by the caller's lexical analysis: the first segment is not bound by a declaration lexically
     * visible at the reference that this snapshot does not index (locals, parameters, body-private declarations).
     * [packageOwner] is the package whose specification or body contains the reference, or null. A reference that is
     * itself an indexed specification fact should be described through its retained [ProjectTypeReference] instead.
     *
     * Every result echoes the request in [ProjectTypeDescription.writtenAnchor]. When the walk stops at the written
     * anchor itself, [ProjectTypeDescription.terminalReference] is empty (no source range is invented); after a value
     * was followed, it is the genuine retained reference. `%ROWTYPE` always stops at the request, also without owner; a
     * one-segment `%TYPE` without owner stops with `ENCLOSING_SCOPE`, as there is no package namespace to search.
     */
    public fun describeType(anchor: ProjectWrittenAnchor, packageOwner: ProjectQualifiedName?): ProjectTypeDescription =
        ProjectTypeDescriber.describe(this, anchor.name, null, packageOwner, anchor)

    /**
     * Composes [describeType] for [name] with supplied external relation [metadata]. [currentSchema] is the schema in
     * which the referencing unit compiles (`ProjectExternalContext.compilationSchema`); it is needed for unqualified
     * relation readings (null gives [ProjectExternalTypeDescription.Status.SCHEMA_CONTEXT_MISSING] there) and to decide
     * schema-qualified ones. The source description is unchanged and returned in [ProjectExternalTypeDescription.source].
     * A source walk stopped at a `%ROWTYPE` anchor with one pending field is read as that relation's column
     * (`customer.name%TYPE` for `g_cust.name%TYPE` where `g_cust` is a `customer%ROWTYPE`); a longer pending path, or
     * one after a column anchor, is no relation reading.
     *
     * Names are read as Oracle reads them. An unqualified relation name is an object of [currentSchema], then a private
     * synonym of it, then a public synonym; synonyms are followed to their target (a synonym of a synonym too, a
     * database link stopping as [ProjectExternalTypeDescription.Status.REMOTE]), and the description lists them in
     * [ProjectExternalTypeDescription.synonyms]. The first segment of a schema-qualified anchor (`hr_app.customer.name`)
     * is read as a schema only when no object of [currentSchema] and no public synonym takes it; an object or public
     * synonym that does is [ProjectExternalTypeDescription.capturingObject]. Absence needs complete coverage: of the
     * schema, and of the public synonyms for an unqualified name or a schema qualifier.
     */
    public fun describeExternalType(
        name: ProjectQualifiedName,
        packageOwner: ProjectQualifiedName?,
        metadata: ProjectExternalMetadata,
        currentSchema: ProjectIdentifier?
    ): ProjectExternalTypeDescription =
        ProjectExternalTypeDescriber.describe(preferring(currentSchema, metadata), name, null, AnchorScope(packageOwner), null, objects(metadata), currentSchema)

    // Every external description is made from the unit compiling in [currentSchema]: its unqualified names prefer the
    // declarations of that schema ([preferring]).

    /** As the name overload, for a retained [reference] (see [describeType] for the reference overload). */
    public fun describeExternalType(
        reference: ProjectTypeReference,
        packageOwner: ProjectQualifiedName?,
        metadata: ProjectExternalMetadata,
        currentSchema: ProjectIdentifier?
    ): ProjectExternalTypeDescription =
        ProjectExternalTypeDescriber.describe(preferring(currentSchema, metadata), reference.name, reference, AnchorScope(packageOwner), null, objects(metadata), currentSchema)

    /**
     * As the name overload, for a caller-written [anchor], with the same lexical precondition as the written
     * [describeType] overload: the caller has excluded local, parameter and body-private captures.
     */
    public fun describeExternalType(
        anchor: ProjectWrittenAnchor,
        packageOwner: ProjectQualifiedName?,
        metadata: ProjectExternalMetadata,
        currentSchema: ProjectIdentifier?
    ): ProjectExternalTypeDescription =
        ProjectExternalTypeDescriber.describe(preferring(currentSchema, metadata), anchor.name, null, AnchorScope(packageOwner), anchor, objects(metadata), currentSchema)

    /**
     * As the anchor overload, for a package [packageOwner] whose specification is in the file the anchor is written in
     * and not in the project: the caller has read that specification and found the anchor's first segment no member of
     * it, so the missing project specification leaves no capture open.
     */
    @JvmSynthetic
    internal fun describeExternalTypeInFile(
        anchor: ProjectWrittenAnchor,
        packageOwner: ProjectQualifiedName?,
        metadata: ProjectExternalMetadata,
        currentSchema: ProjectIdentifier?,
        specificationInFile: Boolean
    ): ProjectExternalTypeDescription =
        ProjectExternalTypeDescriber.describe(
            preferring(currentSchema, metadata), anchor.name, null, AnchorScope(packageOwner, specificationInFile), anchor, objects(metadata), currentSchema
        )

    /**
     * The relation [schema].[name] as the analysis reads it: the answer of [metadata] when it has that relation;
     * otherwise the table of that schema and name created in the project's sources (`CREATE TABLE`), found with the
     * origin of [metadata], or a fixed label for the sources when no metadata was supplied. A relation neither has is
     * the answer of [metadata], except that with no metadata and some table created in the sources it is
     * [ProjectExternalLookup.Status.NOT_COVERED]: the sources never prove a relation absent.
     */
    public fun findRelation(schema: ProjectIdentifier, name: ProjectIdentifier, metadata: ProjectExternalMetadata): ProjectExternalLookup =
        objects(metadata).findRelation(schema, name)

    /**
     * The column [column] of the relation [schema].[name], with the precedence of [findRelation]. A column a source
     * table does not list is [ProjectExternalLookup.Status.COLUMN_NOT_FOUND] only when the table's columns are
     * complete ([ProjectExternalRelation.isColumnsComplete]: a column list, no `AS SELECT`, no object table, no
     * `ALTER TABLE` of the table in the sources), and [ProjectExternalLookup.Status.NOT_COVERED] otherwise.
     */
    public fun findColumn(schema: ProjectIdentifier, name: ProjectIdentifier, column: ProjectIdentifier, metadata: ProjectExternalMetadata): ProjectExternalLookup =
        objects(metadata).findColumn(schema, name, column)

    /**
     * The relations created in the project's sources, each once, in file order: the same values [findRelation] and
     * [findColumn] return for them when the metadata does not have their schema and name. Runtime-unmodifiable.
     */
    public val sourceRelations: List<ProjectExternalRelation>
        get() = immutableList(preparationResult.index.sourceRelations.byName.values)

    /**
     * The synonym [owner].[name] (owner `PUBLIC` for a public synonym) as the analysis reads it: the synonym created
     * with that owner and name in the project's sources (`CREATE [PUBLIC] SYNONYM`), else the one [metadata] supplies;
     * empty when neither has it. Unlike a table, a synonym written in the sources comes before the metadata: it hides the
     * object, relation or synonym the metadata has under the same owner and name, as Oracle reads the object the
     * project creates.
     */
    public fun findSynonym(owner: ProjectIdentifier, name: ProjectIdentifier, metadata: ProjectExternalMetadata): Optional<ProjectExternalSynonym> =
        Optional.ofNullable(objects(metadata).findSynonym(owner, name))

    /**
     * The synonyms created in the project's sources, each once: the same values [findSynonym] returns for their owner
     * and name, whatever the metadata. Runtime-unmodifiable.
     */
    public val sourceSynonyms: List<ProjectExternalSynonym>
        get() = immutableList(objects(ProjectExternalMetadata.none()).writtenSynonyms)

    /**
     * Classified lookup of one package variable or constant by its written [name]. A one-segment name uses the
     * explicit [packageOwner] (with a null owner there is no value namespace to search: nothing is inferred and no
     * package is scanned); a qualified name uses its own prefix and ignores [packageOwner] for candidate selection
     * (the supplied owner is still reported in the result). [ProjectValueResolution.candidates] holds every known
     * declaration with the effective qualified name, of any kind, in index order; only a package value is an eligible
     * target (a package exception or cursor of that name is a candidate, and the status stays `NOT_FOUND_IN_PROJECT`:
     * read the candidate to use it). An unprepared snapshot gives `NOT_PREPARED`, then any preparation failure gives `INCOMPLETE_INDEX`
     * (even without candidates or owner); `NOT_FOUND_IN_PROJECT` is not proof about Oracle. No scope rules, field
     * paths or `%TYPE` interpretation are applied.
     */
    public fun resolvePackageValue(name: ProjectQualifiedName, packageOwner: ProjectQualifiedName?): ProjectValueResolution {
        if (preparationState == ProjectPreparationState.NOT_PREPARED) {
            return ProjectValueResolution.notPrepared(name, packageOwner)
        }
        val reading = if (name.name.segments.size > 1) synonymReading(name) else null
        val effective = when {
            reading != null -> reading.name.takeIf { reading.target != null }
            name.name.segments.size == 1 -> packageOwner?.name?.append(name.name.last)
            else -> name.name
        }
        val occurrences = effective?.let { preparationResult.index.findOccurrences(it) }.orEmpty()
        return ProjectValueResolution.of(name, packageOwner, ProjectSnapshotDeclarations.views(scope, occurrences), failures, reading?.synonyms.orEmpty())
    }

    /**
     * Exact inventory of package procedures and functions declared with exactly this package
     * owner and local name: specifications and bodies, overloads and duplicates, in index order.
     * This is not call resolution: nothing is filtered, paired, deduplicated or ranked, and a
     * body without a specification is not thereby private or public. An empty inventory is not
     * proof that the callable is absent from Oracle.
     */
    public fun findPackageSubprograms(
        packageOwner: ProjectQualifiedName,
        name: ProjectIdentifier
    ): ProjectInventory<ProjectPackageSubprogramView> {
        if (preparationState == ProjectPreparationState.NOT_PREPARED) {
            return ProjectInventory.notPrepared()
        }
        val occurrences = preparationResult.index.findSubprogramOccurrences(packageOwner.name, name.identifier)
        val candidates = ProjectSnapshotDeclarations.views(scope, occurrences).map { it as ProjectPackageSubprogramView }
        return ProjectInventory.of(candidates, failures)
    }

    /**
     * Call candidate discovery for [target] over this snapshot's prepared index, using the project's existing
     * namespace, coverage and precedence rules. Only package SPECIFICATION and STANDALONE procedures/functions are
     * candidates; bodies never are, and a standalone heading whose signature was not retained is evidence only. This
     * is not call resolution: no argument is bound and nothing is selected. No lexical scope or catalog is inferred, and
     * no source is read again. A view from [preferring] with metadata reads the target's first segment as Oracle does,
     * through a private then a public synonym when the compilation schema has no object of that name, and reports the
     * synonyms followed ([ProjectCallCandidates.synonyms]). A one-segment target that STANDARD or DBMS_STANDARD declares
     * as a routine (`LENGTH`, `LOGIN_USER`; [ProjectStandardRoutines]) is never read through a public synonym.
     */
    public fun findCallCandidates(target: ProjectCallTarget): ProjectCallCandidates {
        val reading = synonymReading(target.name, asCall = true)
        if (reading != null && reading.target == null) return ProjectCallCandidates.outsideProject(target, reading)
        val result = ProjectCallCandidateFinder(callContext()).find(target.toInternal(reading?.name))
        return ProjectCallCandidates.of(result, target, scope, failures, reading)
    }

    /**
     * Structural resolution of a call to [target] with [arguments] in a [kind] context: [findCallCandidates], then
     * kind and positional/named/mixed association against each candidate's retained formals, with omitted defaults.
     * An invalid argument notation is reported before anything else. Datatypes and actual expressions are never
     * considered, and nothing is chosen by position: one APPLICABLE candidate of the requested kind under a certain
     * target is [ProjectCallResolution.Status.RESOLVED], several are AMBIGUOUS.
     */
    public fun resolveCall(target: ProjectCallTarget, kind: ProjectCallKind, arguments: ProjectCallArguments): ProjectCallResolution {
        val internalKind = when (kind) {
            ProjectCallKind.PROCEDURE -> InternalCallKind.PROCEDURE
            ProjectCallKind.FUNCTION -> InternalCallKind.FUNCTION
        }
        val reading = synonymReading(target.name, asCall = true)?.takeIf { arguments.notation == ProjectCallArguments.Notation.VALID }
        if (reading != null && reading.target == null) return ProjectCallResolution.outsideProject(target, kind, arguments, reading)
        val result = ProjectCallBinder(callContext()).resolve(target.toInternal(reading?.name), internalKind, arguments.internal)
        return ProjectCallResolution.of(result, target, kind, arguments, scope, failures, reading)
    }

    /**
     * Narrows a [structural] resolution issued by this snapshot with per-actual datatype evidence: [argumentTypes] has
     * one element per written actual (`structural.arguments.arguments`, same order). Each applicable candidate's own
     * bindings are compared with its formals, described with [describeExternalType] under [metadata] (which may be
     * [ProjectExternalMetadata.none]) and [currentSchema]; a candidate is removed only when a binding is proven
     * incompatible on Oracle. The structural result, its candidates and bindings are reused, never recomputed; default
     * expressions are not evaluated. Without evidence the structural RESOLVED/AMBIGUOUS outcome is kept.
     *
     * A BOOLEAN actual for a numeric or character formal, or a numeric or character actual for a BOOLEAN formal, is
     * accepted only when PLSQL_IMPLICIT_CONVERSION_BOOL is on, so such a binding keeps its candidate among the remaining
     * ones. When others remain that need no such conversion, that candidate is not chosen, as Oracle rejects it with the
     * setting at its default: a single other candidate is then selected ([ProjectTypedCallResolution.ranked]), whatever
     * its other actuals (a NULL, an actual of unknown type).
     *
     * When several candidates remain and each is proven to receive the call, the one Oracle prefers is selected
     * ([ProjectTypedCallResolution.ranked]) if the exact types of every actual and of every remaining formal decide it,
     * as Oracle does: a candidate whose formals are each of the same type group as their actuals (numbers;
     * character types and RAW; each other built-in type alone) is preferred to one with a formal of another group, and
     * among those, a candidate wins when on every actual where the formals differ its formal comes first in the actual's
     * preference (for a PLS_INTEGER or an integer literal: PLS_INTEGER, NUMBER, BINARY_FLOAT, BINARY_DOUBLE; for a
     * NUMBER: NUMBER, BINARY_FLOAT, BINARY_DOUBLE, PLS_INTEGER; for a BINARY_DOUBLE: BINARY_DOUBLE, BINARY_FLOAT,
     * NUMBER, PLS_INTEGER; for a BINARY_FLOAT: BINARY_FLOAT, BINARY_DOUBLE, NUMBER, PLS_INTEGER). A predefined subtype
     * counts as its base type. Anything else stays undecided; nothing is chosen by order.
     *
     * A record or collection value is told apart by its declared type, as Oracle does: a formal of a record or
     * collection type declared with `TYPE … IS RECORD`, `IS TABLE OF` or `IS VARRAY` in a package of the project (a
     * subtype counting as its base type) accepts only an actual of that same declared type, so a formal of another
     * declared record or collection type is incompatible even when its fields or element are the same, and a type
     * declared only in the analyzed file is distinct from every project type. The actual's declared type is known from
     * a [ProjectArgumentType.described] description that reaches such a declaration. A `%ROWTYPE` on either side
     * (table, view or cursor), which Oracle compares field by field, an object type (whose subtypes it accepts), a ref
     * cursor, a NULL actual and an actual whose type is not known are never decided by declared type.
     *
     * @throws IllegalArgumentException if a candidate was issued by another snapshot, if the list size differs from the
     * number of written actuals, or if it contains null
     */
    public fun narrowCall(
        structural: ProjectCallResolution,
        argumentTypes: List<ProjectArgumentType>,
        metadata: ProjectExternalMetadata,
        currentSchema: ProjectIdentifier?
    ): ProjectTypedCallResolution = ProjectCallNarrower.narrow(preferring(currentSchema, metadata), structural, argumentTypes, metadata, currentSchema)

    // An unprepared snapshot holds a placeholder empty result; it must stay NOT_PREPARED, not become "prepared".
    private fun callContext(): ProjectAnalysisContext =
        if (preparationState == ProjectPreparationState.NOT_PREPARED) {
            ProjectAnalysisContext.NOT_PREPARED
        } else {
            ProjectAnalysisContext.prepared(preparationResult)
        }

    /**
     * Correlates the package-body procedure/function occurrence [bodyId] with specification
     * occurrences of this same snapshot, using the existing exact heading matching.
     *
     * @throws NullPointerException if [bodyId] is null
     * @throws IllegalArgumentException if the ID was issued by another snapshot, names no
     *   occurrence, or does not identify a package procedure/function with role BODY
     */
    public fun correlateSpecification(bodyId: ProjectDeclarationId): ProjectSpecificationCorrelation {
        require(bodyId.isIssuedBy(scope)) { "Declaration ID was not issued by this snapshot" }
        val occurrence = ProjectSnapshotDeclarations.occurrencesFor(preparationResult.index, bodyId.fileId)
            .getOrNull(bodyId.ordinal)
        requireNotNull(occurrence) { "Declaration ID names no indexed occurrence" }
        val fact = occurrence.declaration
        require(fact is PackageSubprogramDeclaration && fact.role == DeclarationRole.BODY) {
            "Specification correlation requires a package procedure/function BODY declaration"
        }
        val body = ProjectSnapshotDeclarations.views(scope, listOf(occurrence)).single() as ProjectPackageSubprogramView
        val candidates = ProjectSnapshotDeclarations
            .views(scope, preparationResult.index.findSpecificationOccurrences(fact))
            .map { it as ProjectPackageSubprogramView }
        return ProjectSpecificationCorrelation.of(body, candidates, failures)
    }

    /** The authoritative index, for the internal description walk only. */
    @get:JvmSynthetic
    internal val projectIndex: ProjectSymbolIndex get() = preparationResult.index

    /**
     * The written type of the member [name] of a value of the type [type] declares: one record field, or one attribute
     * of an object type, inherited ones included, as [ProjectRecordMemberResolver] finds it, with the package its
     * field is looked up from. Null when the member is not one field or attribute (a method, a collection method, no such
     * member, several, or an attribute list not fully known), or [type] is no such type of this snapshot.
     */
    @JvmSynthetic
    internal fun memberType(type: ProjectDeclarationId, name: OracleIdentifier): ProjectMemberType? {
        val resolved = memberResolution(type, name) as? ProjectRecordMemberResolution.Resolved ?: return null
        val owner = (resolved.declaration as? PackageTypeDeclaration)?.owner?.let(ProjectQualifiedName::wrap)
        return ProjectMemberType(ProjectTypeReference.from(resolved.field.typeRef), owner)
    }

    /**
     * What the member [name] of a value of the type [type] declares is, as [ProjectRecordMemberResolver] finds it: one
     * field or attribute (with the type declaring it), a method set, a collection method, or why there is none. Null
     * without a prepared project, or when [type] is no type of this snapshot.
     */
    @JvmSynthetic
    internal fun memberResolution(type: ProjectDeclarationId, name: OracleIdentifier): ProjectRecordMemberResolution? {
        if (preparationState == ProjectPreparationState.NOT_PREPARED) return null
        val declaration = occurrenceOf(type)?.declaration as? ProjectTypeDeclaration ?: return null
        // Built per call: the snapshot retains only durable facts.
        return ProjectRecordMemberResolver(callContext()).resolve(declaration, name)
    }

    /**
     * The result of calling the method [name], with [arguments], on a value of the object type [type]: the RETURN type
     * of the one method the call binds ([methodCall]), or the type itself for a function returning `SELF` as result.
     * Null when the call binds no single method (ambiguous, several applicable, none, a procedure, an incomplete set),
     * or [name] names no method.
     */
    @JvmSynthetic
    internal fun methodResultType(
        type: ProjectDeclarationId,
        name: OracleIdentifier,
        arguments: com.felipebz.zpa.project.ProjectCallArguments,
        argumentTypes: List<ProjectArgumentType>?,
        metadata: ProjectExternalMetadata,
        currentSchema: ProjectIdentifier?
    ): ProjectMemberType? {
        val actuals = ProjectMethodCallActuals(arguments, argumentTypes)
        val call = methodCall(type, name, ProjectMethodReceiver.VALUE, InternalCallKind.FUNCTION, actuals, metadata, currentSchema) ?: return null
        if (call.status != ProjectMethodCall.Status.RESOLVED) return null
        val selected = call.selected ?: return null
        val method = selected.method
        if (method == null || method.returnsSelf) return ProjectMemberType(null, null, ProjectQualifiedName.wrap(selected.type.name))
        return method.returnType?.let { ProjectMemberType(ProjectTypeReference.from(it), null) }
    }

    /**
     * The binding of a call of the method [name], through [receiver], on the object type [type], with the public views
     * of the type and each candidate method ([methodCall]). A member method through a type name binds `SELF` as its
     * first formal. A call through an incomplete set is [ProjectMethodCallResolution.Status.UNDECIDED]. Null when
     * [methodCall] is.
     */
    @JvmSynthetic
    internal fun methodCallBinding(
        type: ProjectDeclarationId,
        name: OracleIdentifier,
        receiver: ProjectMethodCallResolution.Receiver,
        kind: InternalCallKind,
        actuals: ProjectMethodCallActuals,
        metadata: ProjectExternalMetadata,
        currentSchema: ProjectIdentifier?
    ): ProjectMethodCallResolution? {
        val internalReceiver = when (receiver) {
            ProjectMethodCallResolution.Receiver.VALUE -> ProjectMethodReceiver.VALUE
            ProjectMethodCallResolution.Receiver.SELF -> ProjectMethodReceiver.SELF
            ProjectMethodCallResolution.Receiver.ALONE -> ProjectMethodReceiver.ALONE
            ProjectMethodCallResolution.Receiver.TYPE_NAME -> ProjectMethodReceiver.TYPE_NAME
        }
        val call = methodCall(type, name, internalReceiver, kind, actuals, metadata, currentSchema) ?: return null
        val declared = viewsOf(listOfNotNull(occurrenceOf(type))).single() as ProjectStandaloneTypeView
        val typeViews = IdentityHashMap<StandaloneTypeDeclaration, ProjectStandaloneTypeView>()
        val candidates = call.candidates.associateWith { candidate ->
            val view = typeViews.getOrPut(candidate.type) {
                val occurrence = ProjectSnapshotDeclarations.occurrencesFor(preparationResult.index, candidate.type.fileId.value).first { it.declaration === candidate.type }
                viewsOf(listOf(occurrence)).single() as ProjectStandaloneTypeView
            }
            val applicability = ProjectCallCandidate.Applicability.valueOf(candidate.applicability.name)
            ProjectMethodCallResolution.Candidate(view, view.methods[candidate.type.methods.indexOfFirst { it === candidate.method }], applicability)
        }
        val status = if (!call.complete && call.status != ProjectMethodCall.Status.INVALID_NOTATION) ProjectMethodCallResolution.Status.UNDECIDED
        else ProjectMethodCallResolution.Status.valueOf(call.status.name)
        val selects = status == ProjectMethodCallResolution.Status.RESOLVED || status == ProjectMethodCallResolution.Status.STATIC_ON_INSTANCE
        return ProjectMethodCallResolution(status, receiver, declared, candidates.values.toList(), call.selected?.takeIf { selects }?.let(candidates::get), call.complete)
    }

    /**
     * A call of the method [name] through [receiver] on the object type [type], bound by [ProjectMethodCallBinder].
     * Several applicable methods are narrowed by the types of the [actuals], one per actual in written order, as a
     * package call is ([ProjectCallNarrower.selectByDatatypes]), with each candidate's distance from [type] along its
     * supertypes; null types leave them undecided. Null without a prepared project, when [type] is no object type of
     * this snapshot, or [name] names no method of it.
     */
    private fun methodCall(
        type: ProjectDeclarationId,
        name: OracleIdentifier,
        receiver: ProjectMethodReceiver,
        kind: InternalCallKind,
        actuals: ProjectMethodCallActuals,
        metadata: ProjectExternalMetadata,
        currentSchema: ProjectIdentifier?
    ): ProjectMethodCall? {
        if (preparationState == ProjectPreparationState.NOT_PREPARED) return null
        val declaration = occurrenceOf(type)?.declaration as? StandaloneTypeDeclaration ?: return null
        val members = ProjectRecordMemberResolver(callContext())
        val methods = (if (receiver == ProjectMethodReceiver.ALONE) ownMethods(declaration, name, members) else members.resolve(declaration, name))
            as? ProjectRecordMemberResolution.Method ?: return null
        val types = actuals.types?.takeIf { it.size == actuals.arguments.arguments.size }
        fun formals(candidates: List<ProjectMethodCallCandidate>) =
            candidates.map { c -> c.formalIndices.map { ProjectTypeReference.from(c.parameters[it].typeRef) } }
        val incompatible = types?.let { typed ->
            { candidates: List<ProjectMethodCallCandidate> ->
                ProjectCallNarrower.incompatibleWithAll(preferring(currentSchema), typed, formals(candidates), metadata, currentSchema)
            }
        }
        val byDatatypes = types?.let { types ->
            { candidates: List<ProjectMethodCallCandidate> ->
                val formals = formals(candidates)
                // The binder lists the nearest type's methods first: the first position of a type orders it by distance.
                val levels = candidates.map { c -> candidates.indexOfFirst { it.type === c.type } }
                ProjectCallNarrower.selectByDatatypes(preferring(currentSchema), types, formals, metadata, currentSchema, levels)?.let(candidates::get)
            }
        }
        return ProjectMethodCallBinder(members).bind(methods, receiver, kind, actuals.arguments, byDatatypes, incompatible)
    }

    private fun ownMethods(type: StandaloneTypeDeclaration, name: OracleIdentifier, members: ProjectRecordMemberResolver): ProjectRecordMemberResolution? {
        val own = type.methods.filter { it.name == name && it.methodKind != ProjectMethodKind.CONSTRUCTOR }.map { ProjectMethodCandidate(type, it) }
        if (own.isEmpty()) return null
        return ProjectRecordMemberResolution.Method(type, own, type.methodsComplete && !members.methodsAltered(type))
    }

    /**
     * Whether execution comes back after the call statement [resolution] binds, as the bodies of the project show it:
     * - a call bound to one procedure ([ProjectTypedCallResolution.Status.RESOLVED]) has the flow of its body, a package
     *   procedure's through the body of its package: [ProjectCallCompletion.NEVER_RETURNS] when every path of the body
     *   raises (`RAISE`, `RAISE_APPLICATION_ERROR`, a call that never returns) or loops without an exit,
     *   [ProjectCallCompletion.RETURNS] when some path completes. A recursive call is taken to complete.
     * - a call to a procedure of a package Oracle supplies (`DBMS_*`, `UTL_*`, with or without `SYS.`) when the project
     *   holds no package of that name returns, except `DBMS_STANDARD.RAISE_APPLICATION_ERROR`, which never does.
     *
     * [ProjectCallCompletion.UNKNOWN] answers the rest: a call that binds no single procedure, a procedure the project
     * has no body for, a body with a GOTO or a conditional-compilation selection the settings do not decide, a body
     * whose flow depends on a call that is itself unknown, and a project that is not prepared.
     */
    public fun callCompletion(resolution: ProjectTypedCallResolution): ProjectCallCompletion {
        if (preparationState == ProjectPreparationState.NOT_PREPARED) return ProjectCallCompletion.UNKNOWN
        val index = preparationResult.index
        val flow: Flow = resolution.selected.map { selected ->
            occurrenceOf(selected.declaration.id)?.declaration?.let(index.procedureFlows::ofDeclaration) ?: Flow.UNKNOWN
        }.orElseGet { OracleSuppliedPackages.flow(resolution.structural.target.name.name, index) ?: Flow.UNKNOWN }
        return when (flow) {
            Flow.CONTINUES -> ProjectCallCompletion.RETURNS
            Flow.STOPS -> ProjectCallCompletion.NEVER_RETURNS
            Flow.UNKNOWN -> ProjectCallCompletion.UNKNOWN
        }
    }

    /**
     * Whether no schema object is named [name] for a name written in a unit compiling in [schema]: no project unit may
     * be an object of [schema], and [metadata] holds [schema] and the public synonyms complete, with no object or public
     * synonym of that name. False when a project source failed.
     */
    internal fun provesNoObjectNamed(name: OracleIdentifier, schema: ProjectIdentifier?, metadata: ProjectExternalMetadata): Boolean {
        if (schema == null || preparationState == ProjectPreparationState.NOT_PREPARED || preparationState == ProjectPreparationState.PREPARED_WITH_FAILURES) return false
        if (preparationResult.index.hasUnitPossiblyIn(schema.identifier, name)) return false
        val id = ProjectIdentifier.wrap(name)
        val known = objects(metadata)
        return known.isSchemaComplete(schema) && known.isPublicSynonymsComplete &&
            known.findObject(schema, id) == null && known.findObject(ProjectExternalSynonym.PUBLIC, id) == null
    }

    /**
     * Whether no package variable or constant `first.member` exists for a name written in a unit compiling in [schema]:
     * no object is named [first] ([provesNoObjectNamed]), or [first] is one package specification of the project, the
     * only unit of that name, whose members named [member] are all subprograms.
     */
    internal fun provesNoPackageValue(first: OracleIdentifier, member: OracleIdentifier, schema: ProjectIdentifier?, metadata: ProjectExternalMetadata): Boolean {
        if (provesNoObjectNamed(first, schema, metadata)) return true
        if (schema == null || preparationState == ProjectPreparationState.NOT_PREPARED || preparationState == ProjectPreparationState.PREPARED_WITH_FAILURES) return false
        val index = preparationResult.index
        val spec = index.findOccurrences(QualifiedName(first))
            .singleOrNull { val d = it.declaration; d !is PackageDeclaration || d.role == DeclarationRole.SPECIFICATION }
            ?.takeIf { it.declaration is PackageDeclaration } ?: return false
        val evidence = PackageMemberNames.at(index, spec, member, null)
        return when (evidence.status) {
            MemberNameStatus.NOT_DECLARED -> true
            MemberNameStatus.DECLARED_BEFORE -> PackageMemberNames.members(index, spec, member).let { retained ->
                retained.size == evidence.members.size && retained.all { it is PackageSubprogramDeclaration }
            }
            else -> false
        }
    }

    /** The canonical occurrence behind an ID issued by this snapshot, or null. */
    @JvmSynthetic
    internal fun occurrenceOf(id: ProjectDeclarationId): IndexedDeclaration? =
        if (!id.isIssuedBy(scope)) null
        else ProjectSnapshotDeclarations.occurrencesFor(preparationResult.index, id.fileId).getOrNull(id.ordinal)

    /** Views of indexed occurrences, issued by this snapshot. */
    @JvmSynthetic
    internal fun viewsOf(occurrences: List<IndexedDeclaration>): List<ProjectDeclarationView> =
        ProjectSnapshotDeclarations.views(scope, occurrences)

    private fun inventory(occurrences: List<IndexedDeclaration>): ProjectInventory<ProjectDeclarationView> {
        if (preparationState == ProjectPreparationState.NOT_PREPARED) {
            return ProjectInventory.notPrepared()
        }
        return ProjectInventory.of(ProjectSnapshotDeclarations.views(scope, occurrences), failures)
    }

    internal companion object {
        /**
         * Builds the public snapshot over an already prepared (or unprepared) analysis context.
         * Nothing is read or extracted: the authoritative result and index are reused directly.
         * Each call issues a new identity scope, so callers must create it once per scan.
         */
        @JvmSynthetic
        fun create(context: ProjectAnalysisContext): ProjectSnapshot = when (val state = context.state) {
            ProjectAnalysisContext.State.NotPrepared -> create(
                ProjectIndexPreparationResult(ProjectSymbolIndex.empty(), 0, emptyList()),
                ProjectPreparationState.NOT_PREPARED, emptyList(), emptyList()
            )
            is ProjectAnalysisContext.State.Prepared -> create(
                state.result,
                when (state.kind) {
                    ProjectAnalysisContext.State.Kind.NOT_PREPARED -> ProjectPreparationState.NOT_PREPARED
                    ProjectAnalysisContext.State.Kind.PREPARED_EMPTY -> ProjectPreparationState.PREPARED_EMPTY
                    ProjectAnalysisContext.State.Kind.PREPARED_WITH_DECLARATIONS ->
                        ProjectPreparationState.PREPARED_WITH_DECLARATIONS
                    ProjectAnalysisContext.State.Kind.PREPARED_WITH_FAILURES ->
                        ProjectPreparationState.PREPARED_WITH_FAILURES
                },
                state.result.failures.map { ProjectPreparationFailure.create(it.fileId.value, it.exceptionType) },
                state.result.index.fileIds.map { it.value }
            )
        }

        @JvmSynthetic
        fun create(
            preparationResult: ProjectIndexPreparationResult,
            preparationState: ProjectPreparationState,
            failures: List<ProjectPreparationFailure>,
            fileIds: List<String>
        ) = ProjectSnapshot(preparationResult, preparationState, failures, fileIds)
    }
}

/**
 * The written type of a record field, an object attribute or a method's result, and the package it is looked up from
 * (null for a schema type); or, for a method returning its own type, that type's name.
 */
@OptIn(ZpaExperimentalApi::class)
internal class ProjectMemberType(val typeRef: ProjectTypeReference?, val owner: ProjectQualifiedName?, val typeName: ProjectQualifiedName? = null)
