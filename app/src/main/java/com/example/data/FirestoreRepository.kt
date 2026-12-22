package com.example.data

import android.content.Context
import android.util.Base64
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class FirestoreRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val auth = com.google.firebase.auth.FirebaseAuth.getInstance()
    private val db: FirebaseFirestore = try {
        val app = com.google.firebase.FirebaseApp.getInstance()
        FirebaseFirestore.getInstance(app, DB_NAME)
    } catch (_: Exception) {
        FirebaseFirestore.getInstance()
    }
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _currentProfile = MutableStateFlow<UserProfile?>(null)
    val currentProfile: StateFlow<UserProfile?> = _currentProfile.asStateFlow()

    private val _allConnections = MutableStateFlow<List<ConnectionItem>>(emptyList())
    val allConnections: StateFlow<List<ConnectionItem>> = _allConnections.asStateFlow()

    private val _allRings = MutableStateFlow<List<RemoteRingItem>>(emptyList())
    val allRings: StateFlow<List<RemoteRingItem>> = _allRings.asStateFlow()

    private var connsListener: ListenerRegistration? = null
    private var ringsListener: ListenerRegistration? = null
    private var accountListener: ListenerRegistration? = null

    init {
        ensureAuth {
            val savedUsername = prefs.getString(KEY_ACTIVE_USERNAME, null)
            if (!savedUsername.isNullOrBlank()) {
                val localProfile = UserProfile(savedUsername, savedUsername, savedUsername, 0L, 0L)
                _currentProfile.value = localProfile
                listenToUserData(savedUsername)

                // Sync fresh profile data from Firestore
                db.collection(COL_ACCOUNTS).document(savedUsername).get()
                    .addOnSuccessListener { doc ->
                        if (doc.exists()) {
                            val username = doc.getString("username") ?: savedUsername
                            val createdAt = doc.getLong("createdAtMillis") ?: 0L
                            val updatedAt = doc.getLong("updatedAtMillis") ?: 0L
                            val profile = UserProfile(username, username, username, createdAt, updatedAt)
                            _currentProfile.value = profile
                        }
                    }
            }
        }
    }

    private fun ensureAuth(onReady: () -> Unit) {
        if (auth.currentUser != null) {
            onReady()
        } else {
            auth.signInAnonymously()
                .addOnSuccessListener { onReady() }
                .addOnFailureListener { onReady() }
        }
    }

    private fun listenToUserData(username: String) {
        connsListener?.remove()
        ringsListener?.remove()
        accountListener?.remove()

        accountListener = db.collection(COL_ACCOUNTS).document(username)
            .addSnapshotListener { snap, _ ->
                if (snap == null || !snap.exists()) return@addSnapshotListener
                val cloudAlarmsRaw = snap.get("alarms") as? List<*>
                if (cloudAlarmsRaw != null) {
                    val store = LocalAlarmStore(appContext)
                    val parsed = cloudAlarmsRaw.mapNotNull { item ->
                        val map = item as? Map<*, *> ?: return@mapNotNull null
                        val id = map["id"] as? String ?: return@mapNotNull null
                        val time = map["time"] as? String ?: "07:30"
                        val label = map["label"] as? String ?: ""
                        val days = (map["days"] as? List<*>)?.mapNotNull { (it as? Number)?.toLong() } ?: listOf(0L, 1L, 2L, 3L, 4L, 5L, 6L)
                        val tone = map["tone"] as? String ?: "default"
                        val enabled = map["enabled"] as? Boolean ?: true
                        AlarmItem(id, time, label, days, tone, enabled)
                    }
                    if (parsed.isNotEmpty()) {
                        store.saveCachedAlarms(parsed)
                        com.example.alarm.AlarmScheduler.syncAllAlarms(appContext, parsed)
                    }
                }

                val prefsMap = snap.get("prefs") as? Map<*, *>
                if (prefsMap != null) {
                    val store = LocalAlarmStore(appContext)
                    (prefsMap["theme"] as? String)?.let { store.themeMode = ThemeMode.fromKey(it) }
                    (prefsMap["tone"] as? String)?.let { store.defaultToneId = it }
                    (prefsMap["volumePercent"] as? Number)?.let { store.volumePercent = it.toInt() }
                    (prefsMap["vibrationEnabled"] as? Boolean)?.let { store.vibrationEnabled = it }
                }
            }

        connsListener = db.collection(COL_CONNECTIONS)
            .whereArrayContains("participantUsernames", username)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                val list = snap.documents.mapNotNull { doc ->
                    val participants = (doc.get("participantUsernames") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    val from = doc.getString("fromUsername") ?: ""
                    val to = doc.getString("toUsername") ?: ""
                    ConnectionItem(
                        id = doc.id,
                        fromUid = from,
                        fromUsername = from,
                        toUid = to,
                        toUsername = to,
                        participantUids = participants,
                        status = doc.getString("status") ?: "pending",
                        createdAtMillis = doc.getLong("createdAtMillis") ?: 0L,
                        updatedAtMillis = doc.getLong("updatedAtMillis") ?: 0L
                    )
                }
                _allConnections.value = list
            }

        ringsListener = db.collection(COL_RINGS)
            .whereArrayContains("participantUsernames", username)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                val list = snap.documents.mapNotNull { doc ->
                    val participants = (doc.get("participantUsernames") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    val from = doc.getString("fromUsername") ?: ""
                    val to = doc.getString("toUsername") ?: ""
                    RemoteRingItem(
                        id = doc.id,
                        connectionId = doc.getString("connectionId") ?: "",
                        fromUid = from,
                        fromUsername = from,
                        toUid = to,
                        toUsername = to,
                        participantUids = participants,
                        status = doc.getString("status") ?: "ringing",
                        createdAtMillis = doc.getLong("createdAtMillis") ?: 0L,
                        updatedAtMillis = doc.getLong("updatedAtMillis") ?: 0L,
                        dismissedAtMillis = doc.getLong("dismissedAtMillis")
                    )
                }
                _allRings.value = list
            }
    }

    fun registerAccount(rawUsername: String, rawPassword: String, onResult: (Result<UserProfile>) -> Unit) {
        ensureAuth {
            val clean = normalizeUsername(rawUsername)
            if (!USERNAME_REGEX.matches(clean)) {
                onResult(Result.failure(IllegalArgumentException("اسم المستخدم يجب أن يكون من 3 إلى 24 حرفاً إنجليزياً أو أرقاماً أو (_)")))
                return@ensureAuth
            }
            val cleanPass = rawPassword.trim()
            if (cleanPass.length < 4) {
                onResult(Result.failure(IllegalArgumentException("كلمة المرور يجب أن تكون 4 أرقام أو أحرف على الأقل")))
                return@ensureAuth
            }

            fun doCreateAccount() {
                val salt = generateSalt()
                val hash = hashPassword(cleanPass, salt)
                val now = System.currentTimeMillis()

                val accountData = hashMapOf(
                    "username" to clean,
                    "pin" to cleanPass,
                    "saltBase64" to Base64.encodeToString(salt, Base64.NO_WRAP),
                    "hashBase64" to Base64.encodeToString(hash, Base64.NO_WRAP),
                    "createdAtMillis" to now,
                    "updatedAtMillis" to now
                )

                db.collection(COL_ACCOUNTS).document(clean).set(accountData)
                val profile = UserProfile(clean, clean, clean, now, now)
                setActiveUsername(clean)
                _currentProfile.value = profile
                onResult(Result.success(profile))
            }

            db.collection(COL_ACCOUNTS).document(clean).get()
                .addOnSuccessListener { doc ->
                    if (doc.exists()) {
                        onResult(Result.failure(IllegalStateException("اسم المستخدم @$clean مستخدم بالفعل")))
                    } else {
                        doCreateAccount()
                    }
                }
                .addOnFailureListener {
                    doCreateAccount()
                }
        }
    }

    fun loginAccount(rawUsername: String, rawPassword: String, onResult: (Result<UserProfile>) -> Unit) {
        ensureAuth {
            val clean = normalizeUsername(rawUsername)
            val cleanPass = rawPassword.trim()
            if (clean.isBlank() || cleanPass.isBlank()) {
                onResult(Result.failure(IllegalArgumentException("أدخل اسم المستخدم وكلمة المرور")))
                return@ensureAuth
            }

            db.collection(COL_ACCOUNTS).document(clean).get()
                .addOnSuccessListener { doc ->
                    if (!doc.exists()) {
                        onResult(Result.failure(IllegalStateException("لا يوجد حساب باسم @$clean")))
                        return@addOnSuccessListener
                    }

                    val storedPin = doc.getString("pin") ?: ""
                    val saltStr = doc.getString("saltBase64") ?: ""
                    val hashStr = doc.getString("hashBase64") ?: ""

                    var isValid = false
                    if (storedPin.isNotEmpty() && storedPin == cleanPass) {
                        isValid = true
                    } else if (saltStr.isNotEmpty() && hashStr.isNotEmpty()) {
                        val salt = Base64.decode(saltStr, Base64.NO_WRAP)
                        val expectedHash = Base64.decode(hashStr, Base64.NO_WRAP)
                        val candidateHash = hashPassword(cleanPass, salt)
                        if (MessageDigest.isEqual(expectedHash, candidateHash)) {
                            isValid = true
                        }
                    }

                    if (!isValid) {
                        onResult(Result.failure(IllegalStateException("كلمة المرور غير صحيحة")))
                    } else {
                        val profile = UserProfile(
                            id = clean,
                            username = clean,
                            uid = clean,
                            createdAtMillis = doc.getLong("createdAtMillis") ?: 0L,
                            updatedAtMillis = doc.getLong("updatedAtMillis") ?: 0L
                        )
                        setActiveUsername(clean)
                        _currentProfile.value = profile
                        onResult(Result.success(profile))
                    }
                }
                .addOnFailureListener { err ->
                    onResult(Result.failure(err))
                }
        }
    }

    fun signOut() {
        _currentProfile.value = null
        setActiveUsername(null)
        connsListener?.remove()
        ringsListener?.remove()
        _allConnections.value = emptyList()
        _allRings.value = emptyList()
    }

    fun findProfileByUsername(rawQuery: String, onResult: (UserProfile?) -> Unit) {
        val clean = normalizeUsername(rawQuery)
        if (!USERNAME_REGEX.matches(clean)) {
            onResult(null)
            return
        }
        db.collection(COL_ACCOUNTS).document(clean).get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) onResult(null)
                else {
                    onResult(
                        UserProfile(
                            id = clean,
                            username = clean,
                            uid = clean,
                            createdAtMillis = doc.getLong("createdAtMillis") ?: 0L,
                            updatedAtMillis = doc.getLong("updatedAtMillis") ?: 0L
                        )
                    )
                }
            }
            .addOnFailureListener { onResult(null) }
    }

    fun sendConnectionRequest(targetProfile: UserProfile, onResult: (Result<Unit>) -> Unit) {
        val me = _currentProfile.value
        if (me == null) {
            onResult(Result.failure(IllegalStateException("سجّل دخولك أولاً")))
            return
        }
        if (targetProfile.username == me.username) {
            onResult(Result.failure(IllegalArgumentException("لا يمكنك إضافة نفسك")))
            return
        }
        val sortedUsernames = listOf(me.username, targetProfile.username).sorted()
        val connId = "${sortedUsernames[0]}__${sortedUsernames[1]}"

        val docRef = db.collection(COL_CONNECTIONS).document(connId)
        db.runTransaction { tx ->
            val snap = tx.get(docRef)
            val now = System.currentTimeMillis()
            if (snap.exists()) {
                val status = snap.getString("status")
                if (status == "approved") throw IllegalStateException("هذا الشخص مضاف بالفعل")
                if (status == "pending") throw IllegalStateException("يوجد طلب إضافة قيد الانتظار بالفعل")

                tx.update(docRef, mapOf(
                    "fromUsername" to me.username,
                    "toUsername" to targetProfile.username,
                    "status" to "pending",
                    "updatedAtMillis" to now
                ))
            } else {
                val data = hashMapOf(
                    "fromUsername" to me.username,
                    "toUsername" to targetProfile.username,
                    "participantUsernames" to sortedUsernames,
                    "status" to "pending",
                    "createdAtMillis" to now,
                    "updatedAtMillis" to now
                )
                tx.set(docRef, data)
            }
            null
        }.addOnSuccessListener {
            onResult(Result.success(Unit))
        }.addOnFailureListener {
            onResult(Result.failure(it))
        }
    }

    fun respondToConnection(connId: String, approve: Boolean, onResult: (Result<Unit>) -> Unit) {
        val newStatus = if (approve) "approved" else "declined"
        db.collection(COL_CONNECTIONS).document(connId)
            .update("status", newStatus, "updatedAtMillis", System.currentTimeMillis())
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    fun removeConnection(connId: String, onResult: (Result<Unit>) -> Unit) {
        db.collection(COL_CONNECTIONS).document(connId)
            .delete()
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    fun sendRemoteRing(connection: ConnectionItem, onResult: (Result<RemoteRingItem>) -> Unit) {
        val me = _currentProfile.value
        if (me == null) {
            onResult(Result.failure(IllegalStateException("سجّل دخولك أولاً")))
            return
        }
        val targetUsername = connection.otherUsername(me.username)
        val now = System.currentTimeMillis()
        val ringId = "r_${UUID.randomUUID().toString().replace("-", "").take(12)}"

        val ringData = hashMapOf(
            "connectionId" to connection.id,
            "fromUsername" to me.username,
            "toUsername" to targetUsername,
            "participantUsernames" to listOf(me.username, targetUsername),
            "status" to "ringing",
            "createdAtMillis" to now,
            "updatedAtMillis" to now
        )

        db.collection(COL_RINGS).document(ringId).set(ringData)
            .addOnSuccessListener {
                val ring = RemoteRingItem(
                    id = ringId,
                    connectionId = connection.id,
                    fromUid = me.username,
                    fromUsername = me.username,
                    toUid = targetUsername,
                    toUsername = targetUsername,
                    participantUids = listOf(me.username, targetUsername),
                    status = "ringing",
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    dismissedAtMillis = null
                )
                onResult(Result.success(ring))
            }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    fun dismissRemoteRing(ringId: String, onResult: (Result<Unit>) -> Unit = {}) {
        val now = System.currentTimeMillis()
        db.collection(COL_RINGS).document(ringId)
            .update(
                "status", "dismissed",
                "dismissedAtMillis", now,
                "updatedAtMillis", now
            )
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    fun syncAlarmsToCloud(alarms: List<AlarmItem>) {
        val username = _currentProfile.value?.username ?: return
        val listArr = alarms.map { a ->
            mapOf(
                "id" to a.id,
                "time" to a.time,
                "label" to a.label,
                "days" to a.days,
                "tone" to a.tone,
                "enabled" to a.enabled
            )
        }
        db.collection(COL_ACCOUNTS).document(username)
            .update("alarms", listArr, "updatedAtMillis", System.currentTimeMillis())
    }

    fun syncPrefsToCloud(themeKey: String, toneId: String, volumePercent: Int, vibrationEnabled: Boolean) {
        val username = _currentProfile.value?.username ?: return
        val prefsMap = mapOf(
            "theme" to themeKey,
            "tone" to toneId,
            "volumePercent" to volumePercent,
            "vibrationEnabled" to vibrationEnabled
        )
        db.collection(COL_ACCOUNTS).document(username)
            .update("prefs", prefsMap, "updatedAtMillis", System.currentTimeMillis())
    }

    private fun setActiveUsername(username: String?) {
        prefs.edit().apply {
            if (username == null) {
                remove(KEY_ACTIVE_USERNAME)
            } else {
                putString(KEY_ACTIVE_USERNAME, username)
            }
        }.apply()
        if (username != null) listenToUserData(username)
    }

    companion object {
        private const val PREFS_NAME = "saah_local_accounts_v1"
        private const val KEY_ACTIVE_USERNAME = "active_username"

        private const val DB_NAME = "ai-studio-android-de1a97f2-190f-4b6f-b016-fdc275714dc4"
        private const val COL_ACCOUNTS = "accounts"
        private const val COL_CONNECTIONS = "connections"
        private const val COL_RINGS = "rings"

        private val USERNAME_REGEX = Regex("^[a-z0-9_]{3,24}$")

        @Volatile
        private var INSTANCE: FirestoreRepository? = null

        fun getInstance(context: Context): FirestoreRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: FirestoreRepository(context.applicationContext).also { INSTANCE = it }
            }

        fun normalizeUsername(raw: String): String =
            raw.trim().lowercase().removePrefix("@").replace(Regex("[^a-z0-9_]"), "")

        private fun generateSalt(): ByteArray =
            ByteArray(16).also { SecureRandom().nextBytes(it) }

        private fun hashPassword(password: String, salt: ByteArray): ByteArray {
            val spec = PBEKeySpec(password.toCharArray(), salt, 10_000, 256)
            return try {
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
        }
    }
}
