package com.example.data

import android.content.Context
import android.util.Base64
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class FirestoreRepository private constructor(context: Context) {

    private val db = FirebaseFirestore.getInstance()
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _activeUid = MutableStateFlow<String?>(null)
    private val _currentProfile = MutableStateFlow<UserProfile?>(null)
    val currentProfile: StateFlow<UserProfile?> = _currentProfile.asStateFlow()

    private val _allConnections = MutableStateFlow<List<ConnectionItem>>(emptyList())
    val allConnections: StateFlow<List<ConnectionItem>> = _allConnections.asStateFlow()

    private val _allRings = MutableStateFlow<List<RemoteRingItem>>(emptyList())
    val allRings: StateFlow<List<RemoteRingItem>> = _allRings.asStateFlow()

    private var connsListener: ListenerRegistration? = null
    private var ringsListener: ListenerRegistration? = null

    init {
        val savedUid = prefs.getString(KEY_ACTIVE_UID, null)
        if (savedUid != null) {
            db.collection(COL_ACCOUNTS).document(savedUid).get()
                .addOnSuccessListener { doc ->
                    if (doc.exists()) {
                        val username = doc.getString("username") ?: ""
                        val createdAt = doc.getLong("createdAtMillis") ?: 0L
                        val updatedAt = doc.getLong("updatedAtMillis") ?: 0L
                        val profile = UserProfile(username, username, savedUid, createdAt, updatedAt)
                        _activeUid.value = savedUid
                        _currentProfile.value = profile
                        listenToUserData(savedUid)
                    } else {
                        signOut()
                    }
                }
                .addOnFailureListener {
                    // Assume offline, keep local uid
                    _activeUid.value = savedUid
                    // We can't fully rebuild UserProfile without username unless we save it locally too.
                    // For simplicity, we just save username in prefs.
                    val savedUsername = prefs.getString(KEY_ACTIVE_USERNAME, "") ?: ""
                    if (savedUsername.isNotEmpty()) {
                        _currentProfile.value = UserProfile(savedUsername, savedUsername, savedUid, 0L, 0L)
                        listenToUserData(savedUid)
                    }
                }
        }
    }

    private fun listenToUserData(uid: String) {
        connsListener?.remove()
        ringsListener?.remove()

        connsListener = db.collection(COL_CONNECTIONS)
            .whereArrayContains("participantUids", uid)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                val list = snap.documents.mapNotNull { doc ->
                    val participants = doc.get("participantUids") as? List<String> ?: emptyList()
                    ConnectionItem(
                        id = doc.id,
                        fromUid = doc.getString("fromUid") ?: "",
                        fromUsername = doc.getString("fromUsername") ?: "",
                        toUid = doc.getString("toUid") ?: "",
                        toUsername = doc.getString("toUsername") ?: "",
                        participantUids = participants,
                        status = doc.getString("status") ?: "pending",
                        createdAtMillis = doc.getLong("createdAtMillis") ?: 0L,
                        updatedAtMillis = doc.getLong("updatedAtMillis") ?: 0L
                    )
                }
                _allConnections.value = list
            }

        ringsListener = db.collection(COL_RINGS)
            .whereArrayContains("participantUids", uid)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                val list = snap.documents.mapNotNull { doc ->
                    val participants = doc.get("participantUids") as? List<String> ?: emptyList()
                    RemoteRingItem(
                        id = doc.id,
                        connectionId = doc.getString("connectionId") ?: "",
                        fromUid = doc.getString("fromUid") ?: "",
                        fromUsername = doc.getString("fromUsername") ?: "",
                        toUid = doc.getString("toUid") ?: "",
                        toUsername = doc.getString("toUsername") ?: "",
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
        val clean = normalizeUsername(rawUsername)
        if (!USERNAME_REGEX.matches(clean)) {
            onResult(Result.failure(IllegalArgumentException("اسم المستخدم يجب أن يكون من 3 إلى 24 حرفاً إنجليزياً أو أرقاماً أو (_)")))
            return
        }
        val cleanPass = rawPassword.trim()
        if (cleanPass.length < 4) {
            onResult(Result.failure(IllegalArgumentException("كلمة المرور يجب أن تكون 4 أرقام أو أحرف على الأقل")))
            return
        }

        db.collection(COL_ACCOUNTS).whereEqualTo("username", clean).get()
            .addOnSuccessListener { snap ->
                if (!snap.isEmpty) {
                    onResult(Result.failure(IllegalStateException("اسم المستخدم @$clean مستخدم بالفعل")))
                } else {
                    val uid = "u_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    val salt = generateSalt()
                    val hash = hashPassword(cleanPass, salt)
                    val now = System.currentTimeMillis()

                    val accountData = hashMapOf(
                        "uid" to uid,
                        "username" to clean,
                        "saltBase64" to Base64.encodeToString(salt, Base64.NO_WRAP),
                        "hashBase64" to Base64.encodeToString(hash, Base64.NO_WRAP),
                        "createdAtMillis" to now,
                        "updatedAtMillis" to now
                    )

                    db.collection(COL_ACCOUNTS).document(uid).set(accountData)
                        .addOnSuccessListener {
                            val profile = UserProfile(clean, clean, uid, now, now)
                            _currentProfile.value = profile
                            setActiveUid(uid, clean)
                            onResult(Result.success(profile))
                        }
                        .addOnFailureListener { err ->
                            onResult(Result.failure(err))
                        }
                }
            }
            .addOnFailureListener { err ->
                onResult(Result.failure(err))
            }
    }

    fun loginAccount(rawUsername: String, rawPassword: String, onResult: (Result<UserProfile>) -> Unit) {
        val clean = normalizeUsername(rawUsername)
        val cleanPass = rawPassword.trim()
        if (clean.isBlank() || cleanPass.isBlank()) {
            onResult(Result.failure(IllegalArgumentException("أدخل اسم المستخدم وكلمة المرور")))
            return
        }

        db.collection(COL_ACCOUNTS).whereEqualTo("username", clean).get()
            .addOnSuccessListener { snap ->
                if (snap.isEmpty) {
                    onResult(Result.failure(IllegalStateException("لا يوجد حساب باسم @$clean")))
                    return@addOnSuccessListener
                }
                val doc = snap.documents.first()
                val saltStr = doc.getString("saltBase64") ?: ""
                val hashStr = doc.getString("hashBase64") ?: ""
                val uid = doc.getString("uid") ?: doc.id

                val salt = Base64.decode(saltStr, Base64.NO_WRAP)
                val expectedHash = Base64.decode(hashStr, Base64.NO_WRAP)
                val candidateHash = hashPassword(cleanPass, salt)

                if (!MessageDigest.isEqual(expectedHash, candidateHash)) {
                    onResult(Result.failure(IllegalStateException("كلمة المرور غير صحيحة")))
                } else {
                    val profile = UserProfile(
                        id = clean,
                        username = clean,
                        uid = uid,
                        createdAtMillis = doc.getLong("createdAtMillis") ?: 0L,
                        updatedAtMillis = doc.getLong("updatedAtMillis") ?: 0L
                    )
                    _currentProfile.value = profile
                    setActiveUid(uid, clean)
                    onResult(Result.success(profile))
                }
            }
            .addOnFailureListener { err ->
                onResult(Result.failure(err))
            }
    }

    fun signOut() {
        _currentProfile.value = null
        setActiveUid(null, null)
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
        db.collection(COL_ACCOUNTS).whereEqualTo("username", clean).get()
            .addOnSuccessListener { snap ->
                if (snap.isEmpty) onResult(null)
                else {
                    val doc = snap.documents.first()
                    onResult(
                        UserProfile(
                            id = clean,
                            username = clean,
                            uid = doc.getString("uid") ?: doc.id,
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
        if (targetProfile.uid == me.uid) {
            onResult(Result.failure(IllegalArgumentException("لا يمكنك إضافة نفسك")))
            return
        }
        val sortedUids = listOf(me.uid, targetProfile.uid).sorted()
        val connId = "${sortedUids[0]}__${sortedUids[1]}"

        val docRef = db.collection(COL_CONNECTIONS).document(connId)
        db.runTransaction { tx ->
            val snap = tx.get(docRef)
            val now = System.currentTimeMillis()
            if (snap.exists()) {
                val status = snap.getString("status")
                if (status == "approved") throw IllegalStateException("هذا الشخص مضاف بالفعل")
                if (status == "pending") throw IllegalStateException("يوجد طلب إضافة قيد الانتظار بالفعل")

                tx.update(docRef, mapOf(
                    "fromUid" to me.uid,
                    "fromUsername" to me.username,
                    "toUid" to targetProfile.uid,
                    "toUsername" to targetProfile.username,
                    "status" to "pending",
                    "updatedAtMillis" to now
                ))
            } else {
                val data = hashMapOf(
                    "fromUid" to me.uid,
                    "fromUsername" to me.username,
                    "toUid" to targetProfile.uid,
                    "toUsername" to targetProfile.username,
                    "participantUids" to sortedUids,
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
        val targetUid = connection.otherUid(me.uid)
        val targetUsername = connection.otherUsername(me.uid)
        val now = System.currentTimeMillis()
        val ringId = "r_${UUID.randomUUID().toString().replace("-", "").take(12)}"

        val ringData = hashMapOf(
            "connectionId" to connection.id,
            "fromUid" to me.uid,
            "fromUsername" to me.username,
            "toUid" to targetUid,
            "toUsername" to targetUsername,
            "participantUids" to listOf(me.uid, targetUid),
            "status" to "ringing",
            "createdAtMillis" to now,
            "updatedAtMillis" to now
        )

        db.collection(COL_RINGS).document(ringId).set(ringData)
            .addOnSuccessListener {
                val ring = RemoteRingItem(
                    id = ringId,
                    connectionId = connection.id,
                    fromUid = me.uid,
                    fromUsername = me.username,
                    toUid = targetUid,
                    toUsername = targetUsername,
                    participantUids = listOf(me.uid, targetUid),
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

    private fun setActiveUid(uid: String?, username: String?) {
        _activeUid.value = uid
        prefs.edit().apply {
            if (uid == null) remove(KEY_ACTIVE_UID) else putString(KEY_ACTIVE_UID, uid)
            if (username == null) remove(KEY_ACTIVE_USERNAME) else putString(KEY_ACTIVE_USERNAME, username)
        }.apply()
        if (uid != null) listenToUserData(uid)
    }

    companion object {
        private const val PREFS_NAME = "saah_local_accounts_v1"
        private const val KEY_ACTIVE_UID = "active_uid"
        private const val KEY_ACTIVE_USERNAME = "active_username"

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
