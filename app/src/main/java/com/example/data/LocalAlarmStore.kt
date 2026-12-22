package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class LocalAlarmStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("saah_prefs", Context.MODE_PRIVATE)

    var themeMode: ThemeMode
        get() = ThemeMode.fromKey(prefs.getString(KEY_THEME, ThemeMode.SYSTEM.key))
        set(value) = prefs.edit().putString(KEY_THEME, value.key).apply()

    var defaultToneId: String
        get() = prefs.getString(KEY_TONE, AlarmTone.RADAR.id) ?: AlarmTone.RADAR.id
        set(value) = prefs.edit().putString(KEY_TONE, value).apply()

    var volumePercent: Int
        get() = prefs.getInt(KEY_VOLUME, 100).coerceIn(20, 100)
        set(value) = prefs.edit().putInt(KEY_VOLUME, value.coerceIn(20, 100)).apply()

    var vibrationEnabled: Boolean
        get() = prefs.getBoolean(KEY_VIBRATION, true)
        set(value) = prefs.edit().putBoolean(KEY_VIBRATION, value).apply()

    var seenDismissedCount: Int
        get() = prefs.getInt(KEY_SEEN_DISMISSED, 0)
        set(value) = prefs.edit().putInt(KEY_SEEN_DISMISSED, value).apply()

    fun saveCachedAlarms(alarms: List<AlarmItem>) {
        val arr = JSONArray()
        alarms.forEach { alarm ->
            val obj = JSONObject().apply {
                put("id", alarm.id)
                put("time", alarm.time)
                put("label", alarm.label)
                put("tone", alarm.tone)
                put("enabled", alarm.enabled)
                val daysArr = JSONArray()
                alarm.days.forEach { daysArr.put(it) }
                put("days", daysArr)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_CACHED_ALARMS, arr.toString()).apply()
    }

    fun getCachedAlarms(): List<AlarmItem> {
        val raw = prefs.getString(KEY_CACHED_ALARMS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val daysArr = obj.optJSONArray("days")
                    val days = buildList {
                        if (daysArr != null) {
                            for (j in 0 until daysArr.length()) {
                                add(daysArr.optLong(j))
                            }
                        }
                    }.ifEmpty { listOf(0L, 1L, 2L, 3L, 4L, 5L, 6L) }

                    add(
                        AlarmItem(
                            id = obj.optString("id"),
                            time = obj.optString("time", "07:30"),
                            label = obj.optString("label", ""),
                            days = days,
                            tone = obj.optString("tone", "default"),
                            enabled = obj.optBoolean("enabled", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun isRingHandled(ringId: String): Boolean {
        val handled = prefs.getStringSet(KEY_HANDLED_RINGS, emptySet()) ?: emptySet()
        return ringId in handled
    }

    fun markRingHandled(ringId: String) {
        val current = (prefs.getStringSet(KEY_HANDLED_RINGS, emptySet()) ?: emptySet()).toMutableSet()
        if (current.size > 200) {
            val trimmed = current.toList().takeLast(100).toMutableSet()
            trimmed.add(ringId)
            prefs.edit().putStringSet(KEY_HANDLED_RINGS, trimmed).apply()
        } else {
            current.add(ringId)
            prefs.edit().putStringSet(KEY_HANDLED_RINGS, current).apply()
        }
    }

    companion object {
        private const val KEY_THEME = "theme_mode"
        private const val KEY_TONE = "default_tone"
        private const val KEY_VOLUME = "alarm_volume"
        private const val KEY_VIBRATION = "alarm_vibration"
        private const val KEY_SEEN_DISMISSED = "seen_dismissed_count"
        private const val KEY_CACHED_ALARMS = "cached_alarms_json"
        private const val KEY_HANDLED_RINGS = "handled_ring_ids"
    }
}
