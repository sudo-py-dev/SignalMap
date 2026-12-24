package dev.sudopy.signalmap.check

import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.Result

/** One short message for the person. A [lasting] one stays until the work it tells about is over. */
internal data class Notice(val message: Int, val result: Result? = null, val undo: Undo? = null, val lasting: Boolean = false)

internal sealed interface Undo {
    val check: Check

    data class Logged(override val check: Check) : Undo
    data class Deleted(override val check: Check, val projectId: Long) : Undo
}
