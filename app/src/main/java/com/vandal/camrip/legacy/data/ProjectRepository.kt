package com.vandal.camrip.legacy.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class ProjectRepository(private val context: Context) {
    private val file: File get() = File(context.filesDir, "projects.json")

    @Synchronized
    fun loadProjects(): List<Project> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { i -> arr.getJSONObject(i).toProject() }
                .sortedByDescending { it.updatedAt }
        } catch (_: Exception) { emptyList() }
    }

    fun getProject(id: Long): Project? = loadProjects().firstOrNull { it.id == id }

    @Synchronized
    fun saveProject(project: Project) {
        val list = loadProjects().toMutableList()
        val idx = list.indexOfFirst { it.id == project.id }
        val updated = project.copy(updatedAt = System.currentTimeMillis())
        if (idx >= 0) list[idx] = updated else list.add(0, updated)
        saveAll(list)
    }

    @Synchronized
    fun deleteProject(id: Long) { saveAll(loadProjects().filterNot { it.id == id }) }

    private fun saveAll(list: List<Project>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        file.writeText(arr.toString())
    }
}

private fun Project.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("name", name); put("createdAt", createdAt); put("updatedAt", updatedAt)
    put("clipUri", clipUri); put("clipType", clipType); put("startMs", startMs); put("endMs", endMs)
    put("durationMs", durationMs); put("filter", filter); put("filterIntensity", filterIntensity.toDouble())
}

private fun JSONObject.toProject(): Project = Project(
    id = optLong("id"),
    name = optString("name"),
    createdAt = optLong("createdAt"),
    updatedAt = optLong("updatedAt"),
    clipUri = optString("clipUri"),
    clipType = optString("clipType"),
    startMs = optLong("startMs"),
    endMs = optLong("endMs"),
    durationMs = optLong("durationMs"),
    filter = optString("filter", "none"),
    filterIntensity = optDouble("filterIntensity", 0.7).toFloat()
)
