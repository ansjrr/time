package com.example.data

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Self-contained in-app account, contacts, and ring repository using salted PBKDF2
 * password/PIN hashing (supports 4+ digit PINs or alphanumeric passwords) with ZERO
 * third-party Google Sign-In dependencies or errors.
 */
class LocalAccountRepository private constructor(context: Context) {

    private data class StoredAccount(
        val uid: String,
        val username: String,
        val saltBase64: String,
        val hashBase64: String,
        val createdAtMillis: Long,
        val updatedAtMillis: Long
    ) {
        fun toProfile(): UserProfile = UserProfile(
            id = username,
            username = username,
            uid = uid,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis
        )
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _accounts = MutableStateFlow<List<StoredAccount>>(emptyList())
    private val _activeUid = MutableStateFlow<String?>(null)
    private val _currentProfile = MutableStateFlow<UserProfile?>(null)
    val currentProfile: StateFlow<UserProfile?> = _currentProfile.asStateFlow()

    private val _allConnections = MutableStateFlow<List<ConnectionItem>>(emptyList())
    val allConnections: StateFlow<List<ConnectionItem>> = _allConnections.asStateFlow()

    private val _allRings = MutableStateFlow<List<RemoteRingItem>>(emptyList())
    val allRings: StateFlow<List<RemoteRingItem>> = _allRings.asStateFlow()

    init {
        synchronized(lock) {
            val loadedAccounts = loadAccounts()
            val savedUid = prefs.getString(KEY_ACTIVE_UID, null)
            _accounts.value = loadedAccounts
            _activeUid.value = savedUid
            _currentProfile.value = loadedAccounts.firstOrNull { it.uid == savedUid }?.toProfile()
            _allConnections.value = loadConnections()
            _allRings.value = loadRings()
        }
    }

    fun registerAccount(rawUsername: String, rawPassword: String): Result<UserProfile> {
        val clean = normalizeUsername(rawUsername)
        if (!USERNAME_REGEX.matches(clean)) {
            return Result.failure(
                IllegalArgumentException("اسم المستخدم يجب أن يكون من 3 إلى 24 حرفاً إنجليزياً أو أرقاماً أو (_)")
            )
        }
        val cleanPass = rawPassword.trim()
        if (!PASSWORD_REGEX.matches(cleanPass)) {
            return Result.failure(
                IllegalArgumentException("كلمة المرور يجب أن تكون 4 أرقام أو أحرف على الأقل")
            )
        }

        synchronized(lock) {
            val list = _accounts.value.toMutableList()
            if (list.any { it.username == clean }) {
                return Result.failure(IllegalStateException("اسم المستخدم @$clean مستخدم بالفعل"))
            }
            val now = System.currentTimeMillis()
            val salt = generateSalt()
            val hash = hashPassword(cleanPass, salt)
            val newAccount = StoredAccount(
                uid = "u_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                username = clean,
                saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
                hashBase64 = Base64.encodeToString(hash, Base64.NO_WRAP),
                createdAtMillis = now,
                updatedAtMillis = now
            )
            list.add(newAccount)
            saveAccounts(list)
            _accounts.value = list
            setActiveUidLocked(newAccount.uid)
            return Result.success(newAccount.toProfile())
        }
    }

    fun loginAccount(rawUsername: String, rawPassword: String): Result<UserProfile> {
        val clean = normalizeUsername(rawUsername)
        val cleanPass = rawPassword.trim()
        if (clean.isBlank() || cleanPass.isBlank()) {
            return Result.failure(IllegalArgumentException("أدخل اسم المستخدم وكلمة المرور"))
        }

        synchronized(lock) {
            val account = _accounts.value.firstOrNull { it.username == clean }
                ?: return Result.failure(IllegalStateException("لا يوجد حساب باسم @$clean"))

            val salt = Base64.decode(account.saltBase64, Base64.NO_WRAP)
            val expectedHash = Base64.decode(account.hashBase64, Base64.NO_WRAP)
            val candidateHash = hashPassword(cleanPass, salt)
            if (!MessageDigest.isEqual(expectedHash, candidateHash)) {
                return Result.failure(IllegalStateException("كلمة المرور غير صحيحة"))
            }

            setActiveUidLocked(account.uid)
            return Result.success(account.toProfile())
        }
    }

    fun signOut() {
        synchronized(lock) {
            setActiveUidLocked(null)
        }
    }

    fun findProfileByUsername(rawQuery: String): UserProfile? {
        val clean = normalizeUsername(rawQuery)
        if (!USERNAME_REGEX.matches(clean)) return null
        return _accounts.value.firstOrNull { it.username == clean }?.toProfile()
    }

    fun sendConnectionRequest(targetProfile: UserProfile): Result<Unit> {
        synchronized(lock) {
            val me = _currentProfile.value
                ?: return Result.failure(IllegalStateException("سجّل دخولك أولاً"))
            if (targetProfile.uid == me.uid) {
                return Result.failure(IllegalArgumentException("لا يمكنك إضافة نفسك"))
            }
            val sortedUids = listOf(me.uid, targetProfile.uid).sorted()
            val connId = "${sortedUids[0]}__${sortedUids[1]}"
            val list = _allConnections.value.toMutableList()
            val idx = list.indexOfFirst { it.id == connId }
            val now = System.currentTimeMillis()
            if (idx >= 0) {
                val existing = list[idx]
                when (existing.status) {
                    "approved" -> return Result.failure(IllegalStateException("هذا الشخص مضاف بالفعل"))
                    "pending" -> return Result.failure(IllegalStateException("يوجد طلب إضافة قيد الانتظار بالفعل"))
                    else -> {
                        list[idx] = existing.copy(
                            fromUid = me.uid,
                            fromUsername = me.username,
                            toUid = targetProfile.uid,
                            toUsername = targetProfile.username,
                            status = "pending",
                            updatedAtMillis = now
                        )
                    }
                }
            } else {
                list.add(
                    ConnectionItem(
                        id = connId,
                        fromUid = me.uid,
                        fromUsername = me.username,
                        toUid = targetProfile.uid,
                        toUsername = targetProfile.username,
                        participantUids = sortedUids,
                        status = "pending",
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )
            }
            saveConnections(list)
            _allConnections.value = list
            return Result.success(Unit)
        }
    }

    fun respondToConnection(connId: String, approve: Boolean): Result<Unit> {
        synchronized(lock) {
            val me = _currentProfile.value
                ?: return Result.failure(IllegalStateException("سجّل دخولك أولاً"))
            val list = _allConnections.value.toMutableList()
            val idx = list.indexOfFirst { it.id == connId && it.toUid == me.uid }
            if (idx < 0) return Result.failure(IllegalStateException("الطلب غير موجود"))
            list[idx] = list[idx].copy(
                status = if (approve) "approved" else "declined",
                updatedAtMillis = System.currentTimeMillis()
            )
            saveConnections(list)
            _allConnections.value = list
            return Result.success(Unit)
        }
    }

    fun removeConnection(connId: String): Result<Unit> {
        synchronized(lock) {
            val me = _currentProfile.value
                ?: return Result.failure(IllegalStateException("سجّل دخولك أولاً"))
            val updated = _allConnections.value.filterNot {
                it.id == connId && me.uid in it.participantUids
            }
            saveConnections(updated)
            _allConnections.value = updated
            return Result.success(Unit)
        }
    }

    fun sendRemoteRing(connection: ConnectionItem): Result<RemoteRingItem> {
        synchronized(lock) {
            val me = _currentProfile.value
                ?: return Result.failure(IllegalStateException("سجّل دخولك أولاً"))
            val targetUid = connection.otherUid(me.uid)
            val targetUsername = connection.otherUsername(me.uid)
            val now = System.currentTimeMillis()
            val ring = RemoteRingItem(
                id = "r_${UUID.randomUUID().toString().replace("-", "").take(12)}",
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
            val updated = listOf(ring) + _allRings.value.take(99)
            saveRings(updated)
            _allRings.value = updated
            return Result.success(ring)
        }
    }

    fun dismissRemoteRing(ringId: String): Result<Unit> {
        synchronized(lock) {
            val list = _allRings.value.toMutableList()
            val idx = list.indexOfFirst { it.id == ringId }
            if (idx < 0) return Result.success(Unit)
            val current = list[idx]
            if (current.status == "dismissed") return Result.success(Unit)
            val now = System.currentTimeMillis()
            list[idx] = current.copy(
                status = "dismissed",
                updatedAtMillis = now,
                dismissedAtMillis = now
            )
            saveRings(list)
            _allRings.value = list
            return Result.success(Unit)
        }
    }

    private fun setActiveUidLocked(uid: String?) {
        _activeUid.value = uid
        _currentProfile.value = if (uid == null) null else _accounts.value.firstOrNull { it.uid == uid }?.toProfile()
        prefs.edit().apply {
            if (uid == null) remove(KEY_ACTIVE_UID) else putString(KEY_ACTIVE_UID, uid)
        }.apply()
    }

    private fun loadAccounts(): List<StoredAccount> {
        val raw = prefs.getString(KEY_ACCOUNTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        StoredAccount(
                            uid = o.getString("uid"),
                            username = o.getString("username"),
                            saltBase64 = o.getString("salt"),
                            hashBase64 = o.getString("hash"),
                            createdAtMillis = o.optLong("createdAt", 0L),
                            updatedAtMillis = o.optLong("updatedAt", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAccounts(list: List<StoredAccount>) {
        val arr = JSONArray()
        list.forEach { acc ->
            arr.put(
                JSONObject().apply {
                    put("uid", acc.uid)
                    put("username", acc.username)
                    put("salt", acc.saltBase64)
                    put("hash", acc.hashBase64)
                    put("createdAt", acc.createdAtMillis)
                    put("updatedAt", acc.updatedAtMillis)
                }
            )
        }
        prefs.edit().putString(KEY_ACCOUNTS, arr.toString()).apply()
    }

    private fun loadConnections(): List<ConnectionItem> {
        val raw = prefs.getString(KEY_CONNECTIONS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val pArr = o.optJSONArray("participants")
                    val participants = buildList {
                        if (pArr != null) {
                            for (j in 0 until pArr.length()) add(pArr.getString(j))
                        }
                    }
                    add(
                        ConnectionItem(
                            id = o.getString("id"),
                            fromUid = o.getString("fromUid"),
                            fromUsername = o.getString("fromUsername"),
                            toUid = o.getString("toUid"),
                            toUsername = o.getString("toUsername"),
                            participantUids = participants,
                            status = o.optString("status", "pending"),
                            createdAtMillis = o.optLong("createdAt", 0L),
                            updatedAtMillis = o.optLong("updatedAt", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveConnections(list: List<ConnectionItem>) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("fromUid", c.fromUid)
                    put("fromUsername", c.fromUsername)
                    put("toUid", c.toUid)
                    put("toUsername", c.toUsername)
                    put("participants", JSONArray(c.participantUids))
                    put("status", c.status)
                    put("createdAt", c.createdAtMillis)
                    put("updatedAt", c.updatedAtMillis)
                }
            )
        }
        prefs.edit().putString(KEY_CONNECTIONS, arr.toString()).apply()
    }

    private fun loadRings(): List<RemoteRingItem> {
        val raw = prefs.getString(KEY_RINGS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val pArr = o.optJSONArray("participants")
                    val participants = buildList {
                        if (pArr != null) {
                            for (j in 0 until pArr.length()) add(pArr.getString(j))
                        }
                    }
                    val dismissed = if (o.has("dismissedAt") && !o.isNull("dismissedAt")) {
                        o.optLong("dismissedAt")
                    } else null
                    add(
                        RemoteRingItem(
                            id = o.getString("id"),
                            connectionId = o.optString("connectionId", ""),
                            fromUid = o.getString("fromUid"),
                            fromUsername = o.getString("fromUsername"),
                            toUid = o.getString("toUid"),
                            toUsername = o.getString("toUsername"),
                            participantUids = participants,
                            status = o.optString("status", "ringing"),
                            createdAtMillis = o.optLong("createdAt", 0L),
                            updatedAtMillis = o.optLong("updatedAt", 0L),
                            dismissedAtMillis = dismissed
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveRings(list: List<RemoteRingItem>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("connectionId", r.connectionId)
                    put("fromUid", r.fromUid)
                    put("fromUsername", r.fromUsername)
                    put("toUid", r.toUid)
                    put("toUsername", r.toUsername)
                    put("participants", JSONArray(r.participantUids))
                    put("status", r.status)
                    put("createdAt", r.createdAtMillis)
                    put("updatedAt", r.updatedAtMillis)
                    if (r.dismissedAtMillis != null) {
                        put("dismissedAt", r.dismissedAtMillis)
                    }
                }
            )
        }
        prefs.edit().putString(KEY_RINGS, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "saah_local_accounts_v1"
        private const val KEY_ACCOUNTS = "accounts_json"
        private const val KEY_ACTIVE_UID = "active_uid"
        private const val KEY_CONNECTIONS = "connections_json"
        private const val KEY_RINGS = "rings_json"

        private val USERNAME_REGEX = Regex("^[a-z0-9_]{3,24}$")
        private val PASSWORD_REGEX = Regex("^\\S{4,32}$")
        private val ALLOWED_TONES = setOf("default", "radar", "piezo", "twinbell", "deeppulse", "chime")

        @Volatile
        private var INSTANCE: LocalAccountRepository? = null

        fun getInstance(context: Context): LocalAccountRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: LocalAccountRepository(context.applicationContext).also { INSTANCE = it }
            }

        fun normalizeUsername(raw: String): String =
            raw.trim().lowercase().removePrefix("@").replace(Regex("[^a-z0-9_]"), "")

        fun normalizeTime(raw: String): String {
            val parts = raw.split(":")
            val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
            val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 30
            return "%02d:%02d".format(h, m)
        }

        fun sanitizeTone(tone: String): String =
            if (tone in ALLOWED_TONES) tone else "default"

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
