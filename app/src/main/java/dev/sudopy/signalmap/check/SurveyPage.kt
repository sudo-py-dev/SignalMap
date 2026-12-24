package dev.sudopy.signalmap.check

import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.CheckStore
import dev.sudopy.signalmap.data.SurveyProject

internal const val HISTORY_PAGE = 200
internal const val MAP_LIMIT = 500

/** What the map and its counters show for one project. */
internal data class SurveyMarks(
    val pins: List<Check> = emptyList(),
    val hasOlderPins: Boolean = false,
    val unpinned: Int = 0,
    val sessionCount: Int = 0,
)

internal data class SurveyPage(val history: List<Check> = emptyList(), val marks: SurveyMarks = SurveyMarks())

internal data class ProjectPage(val project: SurveyProject, val page: SurveyPage, val created: Boolean = false)

internal fun CheckStore.surveyMarks(projectId: Long, session: Long?): SurveyMarks {
    val pins = latestPins(MAP_LIMIT + 1, projectId)
    return SurveyMarks(
        pins = pins.take(MAP_LIMIT),
        hasOlderPins = pins.size > MAP_LIMIT,
        unpinned = unpinnedCount(projectId),
        sessionCount = session?.let { surveyCount(it, projectId) } ?: 0,
    )
}

internal fun CheckStore.surveyPage(projectId: Long, session: Long?) = SurveyPage(history(null, HISTORY_PAGE, projectId), surveyMarks(projectId, session))
