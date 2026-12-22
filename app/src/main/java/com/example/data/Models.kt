package com.example.data

enum class ThemeMode(val key: String, val labelAr: String) {
    SYSTEM("system", "تلقائي"),
    LIGHT("light", "فاتح"),
    DARK("dark", "داكن");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class AlarmTone(val id: String, val titleAr: String, val descriptionAr: String) {
    RADAR("radar", "رادار", "نبض حاد وسريع يوقظ فوراً"),
    PIEZO("piezo", "رقمي حاد", "صفير ساعة رقمية كلاسيكية عالي التردد"),
    TWINBELL("twinbell", "جرس معدني", "طرق جرس معدني مزدوج قوي"),
    DEEPPULSE("deeppulse", "نبض عميق", "إيقاع عميق مع رنين معدني واضح"),
    CHIME("chime", "تنبيه فوري", "رنين متصاعد حاد وواضح");

    companion object {
        fun fromId(id: String?): AlarmTone =
            entries.firstOrNull { it.id == id } ?: RADAR
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class AlarmItem(
    val id: String = "",
    val time: String = "07:30",
    val label: String = "",
    val days: List<Long> = listOf(0L, 1L, 2L, 3L, 4L, 5L, 6L),
    val tone: String = "default",
    val enabled: Boolean = true,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    fun hour(): Int = time.split(":").getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
    fun minute(): Int = time.split(":").getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 30
    fun dayIndices(): List<Int> = days.map { it.toInt() }.filter { it in 0..6 }.distinct().sorted()
}

data class UserProfile(
    val id: String = "",
    val username: String = "",
    val uid: String = "",
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
)

data class ConnectionItem(
    val id: String = "",
    val fromUid: String = "",
    val fromUsername: String = "",
    val toUid: String = "",
    val toUsername: String = "",
    val participantUids: List<String> = emptyList(),
    val status: String = "pending",
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    fun otherUid(myUid: String): String = if (fromUid == myUid) toUid else fromUid
    fun otherUsername(myUid: String): String = if (fromUid == myUid) toUsername else fromUsername
}

data class RemoteRingItem(
    val id: String = "",
    val connectionId: String = "",
    val fromUid: String = "",
    val fromUsername: String = "",
    val toUid: String = "",
    val toUsername: String = "",
    val participantUids: List<String> = emptyList(),
    val status: String = "ringing",
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val dismissedAtMillis: Long? = null
)

enum class TriggerSource(val key: String) {
    LOCAL("local"),
    TIMER("timer"),
    REMOTE("remote"),
    PREVIEW("preview");

    companion object {
        fun fromKey(key: String?): TriggerSource =
            entries.firstOrNull { it.key == key } ?: LOCAL
    }
}

data class ActiveAlarmTrigger(
    val source: TriggerSource = TriggerSource.LOCAL,
    val label: String = "منبّه",
    val toneId: String = "radar",
    val ringDocId: String? = null
)

val ARABIC_DAY_LETTERS = listOf("ح", "ن", "ث", "ر", "خ", "ج", "س")
val ARABIC_DAY_NAMES = listOf("الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
val ARABIC_MONTH_NAMES = listOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
)
