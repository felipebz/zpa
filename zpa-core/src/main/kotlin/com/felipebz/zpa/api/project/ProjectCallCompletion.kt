//
// SPDX-FileCopyrightText: 2015 Felipe Zorzo
// SPDX-License-Identifier: LGPL-3.0-or-later
//

package com.felipebz.zpa.api.project

import com.felipebz.zpa.api.annotations.ZpaExperimentalApi

/** Whether execution comes back to the caller after a call statement ([ProjectSnapshot.callCompletion]). */
@ZpaExperimentalApi
public enum class ProjectCallCompletion {
    /** Some path of the procedure completes normally. */
    RETURNS,

    /** Every path of the procedure raises an exception or ends in an endless loop. */
    NEVER_RETURNS,

    /** The procedure, or a call it depends on, is not known well enough to tell. */
    UNKNOWN
}
