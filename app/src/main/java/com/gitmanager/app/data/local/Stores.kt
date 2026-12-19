package com.gitmanager.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gitmanager.app.domain.UploadJob
import com.google.gson.Gson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDs by preferencesDataStore("settings")

/** إعدادات غير حساسة (DataStore). */
@Singleton
class SettingsStore @Inject constructor(@ApplicationContext private val ctx: Context) {
    private val filterKey = stringPreferencesKey("repo_filter")
    val filter: Flow<String> = ctx.settingsDs.data.map { it[filterKey] ?: "الكل" }
    suspend fun setFilter(v: String) { ctx.settingsDs.edit { it[filterKey] = v } }
    suspend fun clear() { ctx.settingsDs.edit { it.clear() } }
}

/** مسودات المحرر (حفظ تلقائي محلي قبل الـ commit). */
@Singleton
class DraftStore @Inject constructor(@ApplicationContext ctx: Context) {
    private val prefs = ctx.getSharedPreferences("drafts", Context.MODE_PRIVATE)
    fun get(key: String): String? = prefs.getString(key, null)
    fun save(key: String, text: String) { prefs.edit().putString(key, text).apply() }
    fun remove(key: String) { prefs.edit().remove(key).apply() }
    fun clear() { prefs.edit().clear().apply() }
}

/** مهام الرفع تُحفظ كملفات JSON لأن WorkManager Data محدود بـ 10KB. */
@Singleton
class UploadJobStore @Inject constructor(@ApplicationContext ctx: Context, private val gson: Gson) {
    private val dir = File(ctx.filesDir, "upload_jobs").apply { mkdirs() }
    fun save(j: UploadJob) { File(dir, "${j.id}.json").writeText(gson.toJson(j)) }
    fun load(id: String): UploadJob? =
        runCatching { gson.fromJson(File(dir, "$id.json").readText(), UploadJob::class.java) }.getOrNull()
    fun delete(id: String) { File(dir, "$id.json").delete() }
    fun clear() { dir.listFiles()?.forEach { it.delete() } }
}
