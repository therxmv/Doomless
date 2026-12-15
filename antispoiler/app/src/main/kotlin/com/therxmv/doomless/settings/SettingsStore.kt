package com.therxmv.doomless.settings

import android.content.Context
import androidx.core.content.edit
import com.therxmv.doomless.match.Presets
import com.therxmv.doomless.match.Strictness
import com.therxmv.doomless.match.Topic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class CoverStyle { BLUR, BLACK }

@Serializable
data class Settings(
  val active: Boolean = true,
  val strictness: Strictness = Strictness.STRICT,
  val marvelEnabled: Boolean = true,
  val userTopics: List<Topic> = emptyList(),
  val cover: CoverStyle = CoverStyle.BLUR,
  val smart: Boolean = false,
) {
  /** The model was trained on Marvel texts only, and Relaxed promises not to hold Reels back for checks. */
  val smartActive get() = smart && active && marvelEnabled && strictness != Strictness.RELAXED

  /** The preset is always taken from the app, so an update can improve its word list. */
  val topics get() = listOf(Presets.marvel.copy(enabled = marvelEnabled)) + userTopics
}

/** Counts only. No captions, authors or video text are ever stored. */
data class Stats(val checked: Int = 0, val hidden: Int = 0, val lastCheckedAt: Long = 0)

/** Shared by the settings screen and the service, which run in the same process. */
class SettingsStore private constructor(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
  private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

  private val _settings = MutableStateFlow(
    prefs.getString("settings", null)?.let { runCatching { json.decodeFromString<Settings>(it) }.getOrNull() } ?: Settings()
  )
  val settings: StateFlow<Settings> = _settings

  private val _stats = MutableStateFlow(
    Stats(prefs.getInt("checked", 0), prefs.getInt("hidden", 0), prefs.getLong("lastCheckedAt", 0))
  )
  val stats: StateFlow<Stats> = _stats

  /** True while this app holds the media volume muted, so a crash can't leave the phone silent. */
  var mutedByApp: Boolean
    get() = prefs.getBoolean("mutedByApp", false)
    set(v) = prefs.edit(commit = true) { putBoolean("mutedByApp", v) }

  fun update(change: (Settings) -> Settings) {
    val next = change(_settings.value)
    _settings.value = next
    prefs.edit { putString("settings", json.encodeToString(Settings.serializer(), next)) }
  }

  fun count(checked: Int, hidden: Int) {
    val s = _stats.value
    val next = Stats(s.checked + checked, s.hidden + hidden, System.currentTimeMillis())
    _stats.value = next
    prefs.edit {
      putInt("checked", next.checked); putInt("hidden", next.hidden); putLong("lastCheckedAt", next.lastCheckedAt)
    }
  }

  companion object {
    @Volatile private var instance: SettingsStore? = null
    fun get(context: Context) = instance ?: synchronized(this) { instance ?: SettingsStore(context).also { instance = it } }
  }
}
