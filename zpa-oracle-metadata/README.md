# zpa-oracle-metadata

Optional module that reads Oracle dictionary metadata (tables, views and their columns, schema object names and
synonyms) into the immutable `ProjectExternalMetadata` used by the ZPA Project System
(`ProjectSnapshot.describeExternalType` and `ProjectSnapshot.narrowCall`).

The module only acquires metadata: name resolution, synonym resolution and reference checks are done by the Project
System from the metadata you give it. The API is experimental (`@ZpaExperimentalApi`).

## Dependency

```kotlin
dependencies {
    implementation("com.felipebz.zpa:zpa-oracle-metadata:<version>")
    // The Oracle JDBC driver is not a transitive dependency; supply the one you use, for example:
    runtimeOnly("com.oracle.database.jdbc:ojdbc17:23.26.3.0.0")
}
```

## Usage

```java
OracleMetadataRequest request = OracleMetadataRequest.builder()
    .schema("HR")                          // whole schema
    .relation("SALES", "CUSTOMERS")        // one relation of another schema
    .publicSynonyms()                      // every public synonym
    .queryTimeout(Duration.ofSeconds(30))
    .build();

OracleMetadataResult result = OracleMetadataAcquisition.acquire(dataSource, request);

ProjectExternalMetadata metadata = result.getMetadata();
ProjectIdentifier hr = ProjectIdentifier.fromSource("\"HR\"");   // schema the analyzed unit compiles in
ProjectExternalTypeDescription d = snapshot.describeExternalType(reference, packageOwner, metadata, hr);
```

Names are exact dictionary names (`HR`, `MixedCase`). The schema passed to Project System queries is the one the
analyzed unit compiles in, not necessarily the acquiring session's.

The `DataSource` must hand out an exclusive connection outside any transaction managed elsewhere (a plain driver
`DataSource` or a pool in auto-commit mode; not a transaction-aware proxy). All queries run in one read-only
transaction. On failure the exception propagates and no partial result is returned; continue with
`ProjectExternalMetadata.none()` if analysis should go on without metadata.

## What is read

Only `ALL_*` views, so the session sees what its privileges allow:

| Request | Views |
|---|---|
| `schema(name)` | `ALL_ALL_TABLES`, `ALL_VIEWS`, `ALL_TAB_COLS`, `ALL_OBJECTS`, `ALL_SYNONYMS` of that owner |
| `relation(schema, name)` | `ALL_ALL_TABLES`, `ALL_VIEWS`, `ALL_TAB_COLS` of those relations |
| `publicSynonyms()` / `publicSynonymsFor(schema)` | `ALL_SYNONYMS` owned by `PUBLIC` (all, or those pointing into the given schemas), and the routine names of `SYS.STANDARD` and `SYS.DBMS_STANDARD` in `ALL_PROCEDURES` |

A call of a routine `STANDARD` or `DBMS_STANDARD` declares is that routine, never a public synonym of the same name; the
names read are the database's own, so a release whose `STANDARD` lacks a routine runs a public synonym of that name.

Object types are read for the requested schemas, for the types their synonyms and the requested public synonyms stand
for, and for the supertypes of each up to a type under none: `ALL_TYPES` (kind and supertype), `ALL_TYPE_ATTRS`,
`ALL_TYPE_METHODS`, `ALL_METHOD_PARAMS` and `ALL_METHOD_RESULTS` (what each type declares itself, not what it
inherits). `OracleMetadataResult` reports how many types, attributes and methods were read and how long that took.
Before 12c the attributes are read without `CHAR_USED`, which the oldest releases do not have: the length semantics of
such an attribute are unknown.

## Coverage

Absence is claimed only where the metadata is complete:

- Every acquired relation lists all its columns, so a missing column is `COLUMN_NOT_FOUND`.
- A schema is complete when it is the session user's own schema, or when you assert it with `completeSchema(name)`
  (zpa does not check the session's privileges; a wrong assertion turns relations the session cannot see into
  `RELATION_NOT_FOUND`). In a complete schema, a missing relation or object name is absent; elsewhere it is only not
  covered.
- Public synonyms are complete only with `publicSynonyms()`: every session sees every public synonym. With
  `publicSynonymsFor(...)` they are never complete.
- An unqualified anchor name can be `RELATION_NOT_FOUND` only when the compilation schema and the public synonyms are
  complete.
- An object type that was not read is not known to be absent.

Requested relations the session cannot see are listed in `OracleMetadataResult.notVisible`.

## Integration tests

Ordinary builds need no database. The database-backed suite starts an Oracle AI Database Free container with
Testcontainers, so it only needs Docker:

```bash
./gradlew :zpa-oracle-metadata:oracleIntegrationTest
```

`ZPA_ORACLE_IMAGE` replaces the image pinned in `gradle.properties` (for example with one already pulled). To run
against an existing database instead, set `ZPA_ORACLE_JDBC_URL`, `ZPA_ORACLE_ADMIN_USER` and
`ZPA_ORACLE_ADMIN_PASSWORD` (an account able to create and drop users). Each run creates its own users and drops them
at the end. Without Docker or those variables the tests are skipped. `ZPA_ORACLE_MEASURE=true` also runs a timing and
memory measurement.
