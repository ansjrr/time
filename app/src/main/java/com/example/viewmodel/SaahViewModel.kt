package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.AlarmPlaybackService
import com.example.alarm.LoudAlarmEngine
import com.example.data.ConnectionItem
import com.example.data.FirestoreRepository
import com.example.data.LocalAlarmStore
import com.example.data.RemoteRingItem
import com.example.data.TriggerSource
import com.example.data.UiState
import com.example.data.UserProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TimerRunState(val labelAr: String) {
    READY("جاهز"),
    RUNNING("يعمل"),
    PAUSED("متوقف مؤقتاً"),
    FINISHED("انتهى")
}

data class TimerUiState(
    val hoursInput: Int = 0,
    val minutesInput: Int = 5,
    val secondsInput: Int = 0,
    val totalSeconds: Int = 300,
    val remainingSeconds: Int = 300,
    val runState: TimerRunState = TimerRunState.READY
)

data class PeopleSearchState(
    val query: String = "",
    val isSearching: Boolean = false,
    val result: UserProfile? = null,
    val notFound: Boolean = false,
    val error: String? = null
)

/**
 * In-app People & Remote Ring ViewModel powered by Firestore
 */
class SaahViewModel(
    private val repository: FirestoreRepository,
    private val localStore: LocalAlarmStore,
    private val appContext: Context
) : ViewModel() {

    val currentProfile: StateFlow<UserProfile?> = repository.currentProfile

    val connectionsState: StateFlow<UiState<List<ConnectionItem>>> = combine(
        repository.currentProfile,
        repository.allConnections
    ) { profile, all ->
        val uid = profile?.uid
        val scoped = if (uid.isNullOrBlank()) {
            emptyList()
        } else {
            all.filter { uid in it.participantUids }
                .sortedByDescending { it.updatedAtMillis.coerceAtLeast(it.createdAtMillis) }
        }
        UiState.Success(scoped)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Success(emptyList())
    )

    val ringsState: StateFlow<UiState<List<RemoteRingItem>>> = combine(
        repository.currentProfile,
        repository.allRings
    ) { profile, all ->
        val uid = profile?.uid
        val scoped = if (uid.isNullOrBlank()) {
            emptyList()
        } else {
            all.filter { uid in it.participantUids }
                .sortedByDescending { it.createdAtMillis }
        }
        UiState.Success(scoped)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Success(emptyList())
    )

    private val _searchState = MutableStateFlow(PeopleSearchState())
    val searchState: StateFlow<PeopleSearchState> = _searchState.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()
    private var toastJob: Job? = null

    private val _inAppDismissBanner = MutableStateFlow<String?>(null)
    val inAppDismissBanner: StateFlow<String?> = _inAppDismissBanner.asStateFlow()
    private var bannerJob: Job? = null

    private val _seenDismissedCount = MutableStateFlow(localStore.seenDismissedCount)
    val seenDismissedCount: StateFlow<Int> = _seenDismissedCount.asStateFlow()

    private val knownDismissedRingIds = mutableSetOf<String>()
    private var initializedRingWatch = false

    init {
        observeIncomingAndDismissedRings()
    }

    private fun observeIncomingAndDismissedRings() {
        viewModelScope.launch {
            ringsState.collect { state ->
                if (state !is UiState.Success) return@collect
                val uid = currentProfile.value?.uid ?: return@collect
                val rings = state.data

                // 1. Incoming live ring for the currently active account -> disguised full-screen alarm
                val incoming = rings
                    .filter { it.toUid == uid && it.status == "ringing" && it.id.isNotBlank() }
                    .maxByOrNull { it.createdAtMillis }

                if (incoming != null && !localStore.isRingHandled(incoming.id)) {
                    localStore.markRingHandled(incoming.id)
                    AlarmPlaybackService.startAlarm(
                        context = appContext,
                        label = "منبّه",
                        toneId = "default",
                        source = TriggerSource.REMOTE,
                        ringDocId = incoming.id
                    )
                }

                // 2. Outgoing rings dismissed -> instant IN-APP confirmation banner (never system tray)
                val myDismissed = rings.filter { it.fromUid == uid && it.status == "dismissed" }
                if (!initializedRingWatch) {
                    myDismissed.forEach { knownDismissedRingIds.add(it.id) }
                    initializedRingWatch = true
                } else {
                    val newlyDismissed = myDismissed.firstOrNull { it.id !in knownDismissedRingIds }
                    myDismissed.forEach { knownDismissedRingIds.add(it.id) }
                    if (newlyDismissed != null) {
                        showInAppDismissBanner("أوقف @${newlyDismissed.toUsername} المنبّه للتو ✓")
                    }
                }
            }
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun registerAccount(rawUsername: String, rawPassword: String) {
        _authError.value = null
        repository.registerAccount(rawUsername, rawPassword) { result ->
            result.onSuccess { profile ->
                initializedRingWatch = false
                knownDismissedRingIds.clear()
                _searchState.value = PeopleSearchState()
                showToast("تم إنشاء الحساب @${profile.username} بنجاح")
            }
            .onFailure { err ->
                _authError.value = err.localizedMessage ?: "تعذر إنشاء الحساب"
            }
        }
    }

    fun loginAccount(rawUsername: String, rawPassword: String) {
        _authError.value = null
        repository.loginAccount(rawUsername, rawPassword) { result ->
            result.onSuccess { profile ->
                initializedRingWatch = false
                knownDismissedRingIds.clear()
                _searchState.value = PeopleSearchState()
                showToast("مرحباً بعودتك @${profile.username}")
            }
            .onFailure { err ->
                _authError.value = err.localizedMessage ?: "تعذر تسجيل الدخول"
            }
        }
    }

    fun signOut() {
        repository.signOut()
        initializedRingWatch = false
        knownDismissedRingIds.clear()
        _searchState.value = PeopleSearchState()
        _authError.value = null
        showToast("تم تسجيل الخروج")
    }

    fun updateSearchQuery(query: String) {
        _searchState.value = _searchState.value.copy(
            query = query,
            notFound = false,
            error = null,
            result = if (query.isBlank()) null else _searchState.value.result
        )
    }

    fun searchUserExact() {
        val clean = FirestoreRepository.normalizeUsername(_searchState.value.query)
        if (clean.length < 3) {
            _searchState.value = _searchState.value.copy(
                error = "أدخل 3 أحرف إنجليزية على الأقل للبحث",
                result = null,
                notFound = false
            )
            return
        }
        repository.findProfileByUsername(clean) { found ->
            val myUid = currentProfile.value?.uid
            _searchState.value = when {
                found == null -> _searchState.value.copy(result = null, notFound = true, error = null)
                found.uid == myUid -> _searchState.value.copy(
                    result = null,
                    notFound = false,
                    error = "هذا هو حسابك الحالي"
                )
                else -> _searchState.value.copy(result = found, notFound = false, error = null)
            }
        }
    }

    fun sendConnectionRequest(target: UserProfile) {
        repository.sendConnectionRequest(target) { result ->
            result.onSuccess {
                _searchState.value = PeopleSearchState()
                showToast("تم إرسال طلب إضافة إلى @${target.username}")
            }
            .onFailure { err ->
                showToast(err.localizedMessage ?: "تعذر إرسال الطلب")
            }
        }
    }

    fun respondToConnection(connId: String, approve: Boolean) {
        repository.respondToConnection(connId, approve) { result ->
            result.onSuccess {
                showToast(if (approve) "تمت الموافقة على الإضافة" else "تم رفض الطلب")
            }
            .onFailure { err ->
                showToast(err.localizedMessage ?: "تعذر تحديث الطلب")
            }
        }
    }

    fun removeConnection(connId: String) {
        repository.removeConnection(connId) { result ->
            result.onSuccess { showToast("تمت إزالة الشخص من القائمة") }
            .onFailure { err -> showToast(err.localizedMessage ?: "تعذر إزالة الشخص") }
        }
    }

    fun sendRemoteRing(connection: ConnectionItem) {
        LoudAlarmEngine.playTactileClick()
        repository.sendRemoteRing(connection) { result ->
            result.onSuccess {
                showToast("تم إرسال التنبيه إلى @${connection.otherUsername(currentProfile.value?.uid.orEmpty())}")
            }
            .onFailure { err ->
                showToast(err.localizedMessage ?: "تعذر إرسال التنبيه")
            }
        }
    }

    fun markActivitySeen(currentDismissedCount: Int) {
        localStore.seenDismissedCount = currentDismissedCount
        _seenDismissedCount.value = currentDismissedCount
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _toastMessage.value = message
        toastJob = viewModelScope.launch {
            delay(2600L)
            _toastMessage.value = null
        }
    }

    fun dismissInAppBanner() {
        bannerJob?.cancel()
        _inAppDismissBanner.value = null
    }

    private fun showInAppDismissBanner(message: String) {
        bannerJob?.cancel()
        _inAppDismissBanner.value = message
        bannerJob = viewModelScope.launch {
            delay(5000L)
            _inAppDismissBanner.value = null
        }
    }
}
