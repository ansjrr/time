package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.AlarmPlaybackService
import com.example.alarm.AlarmScheduler
import com.example.alarm.LoudAlarmEngine
import com.example.data.AlarmItem
import com.example.data.FirestoreRepository
import com.example.data.LocalAlarmStore
import com.example.data.ThemeMode
import com.example.data.TriggerSource
import com.example.data.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 100% Local-First ViewModel powering Alarms, Timer, Audio Engine, and Appearance Settings
 * immediately on app launch with ZERO login screen blocking the clock app.
 */
class LocalClockViewModel(
    private val localStore: LocalAlarmStore,
    private val appContext: Context
) : ViewModel() {

    private val _alarms = MutableStateFlow(localStore.getCachedAlarms().sortedBy { it.time })
    val alarmsState: StateFlow<UiState<List<AlarmItem>>> = MutableStateFlow<UiState<List<AlarmItem>>>(
        UiState.Success(_alarms.value)
    ).also { uiFlow ->
        viewModelScope.launch {
            _alarms.collect { list ->
                uiFlow.value = UiState.Success(list)
            }
        }
    }.asStateFlow()

    private val _themeMode = MutableStateFlow(localStore.themeMode)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _defaultToneId = MutableStateFlow(localStore.defaultToneId)
    val defaultToneId: StateFlow<String> = _defaultToneId.asStateFlow()

    private val _volumePercent = MutableStateFlow(localStore.volumePercent)
    val volumePercent: StateFlow<Int> = _volumePercent.asStateFlow()

    private val _vibrationEnabled = MutableStateFlow(localStore.vibrationEnabled)
    val vibrationEnabled: StateFlow<Boolean> = _vibrationEnabled.asStateFlow()

    private val _previewingToneId = MutableStateFlow<String?>(null)
    val previewingToneId: StateFlow<String?> = _previewingToneId.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()
    private var toastJob: Job? = null

    private val _timerState = MutableStateFlow(TimerUiState())
    val timerState: StateFlow<TimerUiState> = _timerState.asStateFlow()
    private var timerJob: Job? = null
    private var timerTargetEndMillis: Long = 0L

    init {
        AlarmScheduler.syncAllAlarms(appContext, _alarms.value)
    }

    // =========================================================================
    // ALARM ACTIONS (Instant local persistence + AlarmManager exact scheduling)
    // =========================================================================

    fun saveAlarm(
        editingAlarmId: String?,
        time: String,
        label: String,
        days: List<Int>,
        tone: String
    ) {
        val cleanTime = normalizeTime(time)
        val cleanLabel = label.trim().take(80)
        val cleanDays = days.filter { it in 0..6 }.distinct().sorted().map { it.toLong() }
            .ifEmpty { listOf(0L, 1L, 2L, 3L, 4L, 5L, 6L) }
        val cleanTone = sanitizeTone(tone)

        val current = _alarms.value.toMutableList()
        if (editingAlarmId.isNullOrBlank()) {
            val newAlarm = AlarmItem(
                id = "a_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                time = cleanTime,
                label = cleanLabel,
                days = cleanDays,
                tone = cleanTone,
                enabled = true
            )
            current.add(newAlarm)
            persistAndSchedule(current)
            showToast("تمت إضافة المنبّه")
        } else {
            val idx = current.indexOfFirst { it.id == editingAlarmId }
            if (idx >= 0) {
                current[idx] = current[idx].copy(
                    time = cleanTime,
                    label = cleanLabel,
                    days = cleanDays,
                    tone = cleanTone,
                    enabled = true
                )
                persistAndSchedule(current)
                showToast("تم تحديث المنبّه")
            }
        }
    }

    fun toggleAlarm(alarm: AlarmItem) {
        val updated = _alarms.value.map { item ->
            if (item.id == alarm.id) item.copy(enabled = !item.enabled) else item
        }
        persistAndSchedule(updated)
    }

    fun deleteAlarm(alarmId: String) {
        AlarmScheduler.cancelAlarm(appContext, alarmId)
        val updated = _alarms.value.filterNot { it.id == alarmId }
        persistAndSchedule(updated)
        showToast("تم حذف المنبّه")
    }

    private fun persistAndSchedule(list: List<AlarmItem>) {
        val sorted = list.sortedBy { it.time }
        _alarms.value = sorted
        localStore.saveCachedAlarms(sorted)
        AlarmScheduler.syncAllAlarms(appContext, sorted)
        try {
            com.example.data.FirestoreRepository.getInstance(appContext).syncAlarmsToCloud(sorted)
        } catch (_: Exception) {}
    }

    // =========================================================================
    // TIMER ACTIONS
    // =========================================================================

    fun setTimerPreset(seconds: Int) {
        if (_timerState.value.runState == TimerRunState.RUNNING) return
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        _timerState.value = TimerUiState(
            hoursInput = h,
            minutesInput = m,
            secondsInput = s,
            totalSeconds = seconds,
            remainingSeconds = seconds,
            runState = TimerRunState.READY
        )
    }

    fun updateTimerInputs(hours: Int, minutes: Int, seconds: Int) {
        if (_timerState.value.runState == TimerRunState.RUNNING) return
        val h = hours.coerceIn(0, 23)
        val m = minutes.coerceIn(0, 59)
        val s = seconds.coerceIn(0, 59)
        val total = h * 3600 + m * 60 + s
        _timerState.value = TimerUiState(
            hoursInput = h,
            minutesInput = m,
            secondsInput = s,
            totalSeconds = total,
            remainingSeconds = total,
            runState = TimerRunState.READY
        )
    }

    fun toggleTimer() {
        val current = _timerState.value
        if (current.runState == TimerRunState.RUNNING) {
            timerJob?.cancel()
            timerJob = null
            AlarmScheduler.cancelTimerExpiry(appContext)
            _timerState.value = current.copy(runState = TimerRunState.PAUSED)
        } else {
            val startLeft = if (current.remainingSeconds <= 0) {
                current.hoursInput * 3600 + current.minutesInput * 60 + current.secondsInput
            } else {
                current.remainingSeconds
            }
            if (startLeft <= 0) {
                showToast("اختر مدة للمؤقت أولاً")
                return
            }
            val total = if (current.totalSeconds < startLeft) startLeft else current.totalSeconds
            timerTargetEndMillis = System.currentTimeMillis() + startLeft * 1000L
            AlarmScheduler.scheduleTimerExpiry(appContext, timerTargetEndMillis, _defaultToneId.value)

            _timerState.value = current.copy(
                totalSeconds = total,
                remainingSeconds = startLeft,
                runState = TimerRunState.RUNNING
            )

            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                while (true) {
                    val leftMs = timerTargetEndMillis - System.currentTimeMillis()
                    val leftSec = ((leftMs + 500L) / 1000L).toInt().coerceAtLeast(0)
                    _timerState.value = _timerState.value.copy(remainingSeconds = leftSec)
                    if (leftMs <= 0L) {
                        AlarmScheduler.cancelTimerExpiry(appContext)
                        _timerState.value = _timerState.value.copy(
                            remainingSeconds = 0,
                            runState = TimerRunState.FINISHED
                        )
                        AlarmPlaybackService.startAlarm(
                            context = appContext,
                            label = "المؤقت",
                            toneId = _defaultToneId.value,
                            source = TriggerSource.TIMER
                        )
                        break
                    }
                    delay(250L)
                }
            }
        }
    }

    fun resetTimer() {
        timerJob?.cancel()
        timerJob = null
        AlarmScheduler.cancelTimerExpiry(appContext)
        val cur = _timerState.value
        val total = cur.hoursInput * 3600 + cur.minutesInput * 60 + cur.secondsInput
        _timerState.value = cur.copy(
            totalSeconds = total,
            remainingSeconds = total,
            runState = TimerRunState.READY
        )
    }

    // =========================================================================
    // SETTINGS & AUDIO PREVIEW
    // =========================================================================

    fun setThemeMode(mode: ThemeMode) {
        localStore.themeMode = mode
        _themeMode.value = mode
        syncSettingsToCloud()
    }

    fun setDefaultTone(toneId: String) {
        localStore.defaultToneId = toneId
        _defaultToneId.value = toneId
        syncSettingsToCloud()
    }

    fun setVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(20, 100)
        localStore.volumePercent = clamped
        _volumePercent.value = clamped
        syncSettingsToCloud()
    }

    fun setVibrationEnabled(enabled: Boolean) {
        localStore.vibrationEnabled = enabled
        _vibrationEnabled.value = enabled
        syncSettingsToCloud()
    }

    private fun syncSettingsToCloud() {
        try {
            com.example.data.FirestoreRepository.getInstance(appContext).syncPrefsToCloud(
                themeKey = _themeMode.value.key,
                toneId = _defaultToneId.value,
                volumePercent = _volumePercent.value,
                vibrationEnabled = _vibrationEnabled.value
            )
        } catch (_: Exception) {}
    }

    fun toggleTonePreview(toneId: String) {
        if (_previewingToneId.value == toneId) {
            stopTonePreview()
        } else {
            _previewingToneId.value = toneId
            LoudAlarmEngine.preview(
                context = appContext,
                toneId = toneId,
                volumePercent = _volumePercent.value,
                onComplete = {
                    if (_previewingToneId.value == toneId) {
                        _previewingToneId.value = null
                    }
                }
            )
        }
    }

    fun stopTonePreview() {
        LoudAlarmEngine.stop(appContext)
        _previewingToneId.value = null
    }

    fun previewDisguisedAlarmScreen() {
        stopTonePreview()
        AlarmPlaybackService.startAlarm(
            context = appContext,
            label = "منبّه",
            toneId = _defaultToneId.value,
            source = TriggerSource.PREVIEW
        )
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _toastMessage.value = message
        toastJob = viewModelScope.launch {
            delay(2600L)
            _toastMessage.value = null
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        stopTonePreview()
    }
    
    companion object {
        private val ALLOWED_TONES = setOf("default", "radar", "piezo", "twinbell", "deeppulse", "chime")
        
        fun normalizeTime(raw: String): String {
            val parts = raw.split(":")
            val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
            val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 30
            return "%02d:%02d".format(h, m)
        }

        fun sanitizeTone(tone: String): String =
            if (tone in ALLOWED_TONES) tone else "default"
    }
}
