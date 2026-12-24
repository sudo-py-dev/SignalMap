package dev.sudopy.signalmap.data

internal const val DEFAULT_PROJECT_ID = 1L
internal const val PROJECT_NAME_LIMIT = 60

internal data class SurveyProject(val id: Long, val name: String?)

internal fun projectName(raw: String): String? = raw.trim().takeIf { name ->
    name.isNotEmpty() && name.length <= PROJECT_NAME_LIMIT && name.none(Char::isISOControl)
}
