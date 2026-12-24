package dev.sudopy.signalmap.project

import android.content.Context
import dev.sudopy.signalmap.data.DEFAULT_PROJECT_ID

/** Which project is open, and which projects have an ended survey. Kept between app starts. */
internal class ProjectMemory(context: Context) {
    private val preferences = context.getSharedPreferences("survey_projects", Context.MODE_PRIVATE)

    val selectedId: Long get() = preferences.getLong("selected", DEFAULT_PROJECT_ID)

    fun isStopped(projectId: Long): Boolean = preferences.getBoolean("stopped_$projectId", false)

    fun remember(projectId: Long, stopped: Boolean, endedProjectId: Long? = null) {
        val editor = preferences.edit().putLong("selected", projectId).putBoolean("stopped_$projectId", stopped)
        endedProjectId?.let { editor.putBoolean("stopped_$it", true) }
        editor.apply()
    }
}
