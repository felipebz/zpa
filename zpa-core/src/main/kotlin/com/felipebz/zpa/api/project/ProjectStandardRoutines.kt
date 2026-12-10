//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi

/**
 * The routines the packages `SYS.STANDARD` and `SYS.DBMS_STANDARD` declare. Oracle reads a one-segment name that one of
 * them declares as that routine, before any object of a schema: a public synonym of the same name is never read for it.
 * The names are the database's own, so a database whose packages lack a routine (`NVL2`, `JSON_VALUE`) runs a public
 * synonym of that name.
 */
@ZpaExperimentalApi
public object ProjectStandardRoutines {
    /**
     * Whether STANDARD or DBMS_STANDARD declares a routine named [name], as [metadata] knows them: exactly the names
     * the database gave when the metadata holds them ([ProjectExternalMetadata.Builder.standardRoutines]), else a fixed
     * list of the names of a recent release. Subprograms the metadata holds under `SYS.STANDARD` and `SYS.DBMS_STANDARD`
     * count in both cases.
     */
    @JvmStatic
    public fun declares(name: ProjectIdentifier, metadata: ProjectExternalMetadata): Boolean =
        name.identifier.lookupName in (metadata.standardRoutines ?: StandardRoutines.FIXED_NAMES) ||
            metadata.findSubprograms(StandardRoutines.SYS, StandardRoutines.STANDARD, name).isNotEmpty() ||
            metadata.findSubprograms(StandardRoutines.SYS, StandardRoutines.DBMS_STANDARD, name).isNotEmpty()
}
