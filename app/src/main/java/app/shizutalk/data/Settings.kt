package app.shizutalk.data

import app.shizutalk.summary.SummaryModel
import android.content.Context
import android.content.SharedPreferences
import app.shizutalk.shell.AudioQuality
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class Settings internal constructor(private val prefs: SharedPreferences) {
    companion object {
        @Volatile private var instance: Settings? = null
        fun get(context: Context): Settings = instance ?: synchronized(this) {
            instance ?: Settings(context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)).also { instance = it }
        }

        internal val RESET_KEYS = listOf(
            "recordFormat", "recordQuality", "recordMono", "muteMySide",
            "playbackBoostDb", "playbackSpeed", "skipSilence", "splitSides", "evenSides", "earpieceMode",
            "notifyOnePerCall", "notifySaved", "notifyTranscript", "notifySummary", "notifyOffer", "notifyProblems", "notifyShizuku", "notifyUpdate",
            "autoUpdateCheck",
            "themeMode", "dynamicColor",
            "swipeRight", "swipeLeft", "chipOrder", "autoTranscribe", "autoSummarize", "aiSearch",
        )
    }

    private val _version = MutableStateFlow(0)

    val version: StateFlow<Int> = _version

    private fun changed() { _version.value++ }

    fun resetToDefaults(rules: CallRules) {
        prefs.edit().apply { RESET_KEYS.forEach(::remove) }.apply()
        rules.resetVibrate()
        changed()
    }

    private val legacyRecordMode: RecordMode
        get() = prefs.getString("recordMode", null)?.let { runCatching { RecordMode.valueOf(it) }.getOrNull() }
            ?: if (prefs.getBoolean("autoRecord", true)) RecordMode.ALL else RecordMode.MANUAL

    var autoRecord: AutoRecord
        get() = if (!prefs.contains("auto_contacts_in")) AutoRecord.from(legacyRecordMode) else AutoRecord(
            contactsIn = prefs.getBoolean("auto_contacts_in", false),
            contactsOut = prefs.getBoolean("auto_contacts_out", false),
            othersIn = prefs.getBoolean("auto_others_in", false),
            othersOut = prefs.getBoolean("auto_others_out", false),
            hiddenIn = prefs.getBoolean("auto_hidden_in", false),
        )
        set(v) {
            prefs.edit()
                .putBoolean("auto_contacts_in", v.contactsIn)
                .putBoolean("auto_contacts_out", v.contactsOut)
                .putBoolean("auto_others_in", v.othersIn)
                .putBoolean("auto_others_out", v.othersOut)
                .putBoolean("auto_hidden_in", v.hiddenIn)
                .apply()
            changed()
        }

    var recordMode: RecordMode
        get() = autoRecord.mode
        set(v) { if (v != RecordMode.SOME) autoRecord = AutoRecord.from(v) }

    var recordFormat: String
        get() = AudioQuality.normalize(prefs.getString("recordFormat", null))
        set(v) { prefs.edit().putString("recordFormat", v).apply(); changed() }

    var recordQuality: Int
        get() = prefs.getInt("recordQuality", AudioQuality.STANDARD).coerceIn(AudioQuality.SMALL, AudioQuality.HIGH)
        set(v) { prefs.edit().putInt("recordQuality", v).apply(); changed() }

    var recordMono: Boolean
        get() = prefs.getBoolean("recordMono", false)
        set(v) { prefs.edit().putBoolean("recordMono", v).apply(); changed() }

    var muteMySide: Boolean
        get() = prefs.getBoolean("muteMySide", false)
        set(v) { prefs.edit().putBoolean("muteMySide", v).apply(); changed() }

    var playbackBoostDb: Int
        get() = prefs.getInt("playbackBoostDb", 0)
        set(v) { prefs.edit().putInt("playbackBoostDb", v.coerceIn(0, 12)).apply() }

    var playbackSpeed: Float
        get() = prefs.getFloat("playbackSpeed", 1f).takeIf { it in 0.5f..3f } ?: 1f
        set(v) { prefs.edit().putFloat("playbackSpeed", v).apply() }

    var skipSilence: Boolean
        get() = prefs.getBoolean("skipSilence", false)
        set(v) { prefs.edit().putBoolean("skipSilence", v).apply() }

    var bothEars: Boolean
        get() = !prefs.getBoolean("splitSides", false)
        set(v) { prefs.edit().putBoolean("splitSides", !v).remove("bothEars").apply() }

    var evenSides: Boolean
        get() = prefs.getBoolean("evenSides", true)
        set(v) { prefs.edit().putBoolean("evenSides", v).apply() }

    var earpieceMode: Boolean
        get() = prefs.getBoolean("earpieceMode", true)
        set(v) { prefs.edit().putBoolean("earpieceMode", v).apply() }

    var autoDeleteDays: Int
        get() = prefs.getInt("autoDeleteDays", 0)
        set(v) { prefs.edit().putInt("autoDeleteDays", v).apply(); changed() }

    var autoDeleteKeepText: Boolean
        get() = prefs.getBoolean("autoDeleteKeepText", true)
        set(v) { prefs.edit().putBoolean("autoDeleteKeepText", v).apply(); changed() }

    var binDays: Int
        get() = prefs.getInt("binDays", 30)
        set(v) { prefs.edit().putInt("binDays", v).apply(); changed() }

    var storageFolder: String?
        get() {
            prefs.getString("storageFolder", null)?.let { return it }
            val legacy = prefs.getString("copyFolder", null) ?: return null
            prefs.edit().putString("storageFolder", legacy).remove("copyFolder").apply()
            return legacy
        }
        set(v) { prefs.edit().putString("storageFolder", v).remove("copyFolder").apply(); changed() }

    var storageFolderSince: Long
        get() {
            if (!prefs.contains("storageFolderSince")) prefs.edit().putLong("storageFolderSince", System.currentTimeMillis()).apply()
            return prefs.getLong("storageFolderSince", 0L)
        }
        set(v) { prefs.edit().putLong("storageFolderSince", v).apply(); changed() }

    var autoUpdateCheck: Boolean
        get() = prefs.getBoolean("autoUpdateCheck", true)
        set(v) { prefs.edit().putBoolean("autoUpdateCheck", v).apply(); changed() }

    var lastUpdateCheck: Long
        get() = prefs.getLong("lastUpdateCheck", 0L)
        set(v) { prefs.edit().putLong("lastUpdateCheck", v).apply() }

    var skippedVersion: String?
        get() = prefs.getString("skippedVersion", null)
        set(v) { prefs.edit().putString("skippedVersion", v).apply() }

    var notifyUpdate: Boolean
        get() = prefs.getBoolean("notifyUpdate", true)
        set(v) { prefs.edit().putBoolean("notifyUpdate", v).apply(); changed() }

    var notifiedUpdate: String?
        get() = prefs.getString("notifiedUpdate", null)
        set(v) { prefs.edit().putString("notifiedUpdate", v).apply() }

    var notifyOnePerCall: Boolean
        get() = prefs.getBoolean("notifyOnePerCall", true)
        set(v) { prefs.edit().putBoolean("notifyOnePerCall", v).apply(); changed() }

    var notifySaved: Boolean
        get() = prefs.getBoolean("notifySaved", true)
        set(v) { prefs.edit().putBoolean("notifySaved", v).apply(); changed() }

    var notifyTranscript: Boolean
        get() = prefs.getBoolean("notifyTranscript", false)
        set(v) { prefs.edit().putBoolean("notifyTranscript", v).apply(); changed() }

    var notifySummary: Boolean
        get() = prefs.getBoolean("notifySummary", false)
        set(v) { prefs.edit().putBoolean("notifySummary", v).apply(); changed() }

    var notifyOffer: Boolean
        get() = prefs.getBoolean("notifyOffer", true)
        set(v) { prefs.edit().putBoolean("notifyOffer", v).apply(); changed() }

    var notifyProblems: Boolean
        get() = prefs.getBoolean("notifyProblems", true)
        set(v) { prefs.edit().putBoolean("notifyProblems", v).apply(); changed() }

    var notifyShizuku: Boolean
        get() = prefs.getBoolean("notifyShizuku", true)
        set(v) { prefs.edit().putBoolean("notifyShizuku", v).apply(); changed() }

    var onboardingDone: Boolean
        get() = prefs.getBoolean("onboardingDone", false)
        set(v) { prefs.edit().putBoolean("onboardingDone", v).apply(); changed() }

    var autoTranscribe: Boolean
        get() = prefs.getBoolean("autoTranscribe", true)
        set(v) { prefs.edit().putBoolean("autoTranscribe", v).apply(); changed() }

    var autoSummarize: Boolean
        get() = prefs.getBoolean("autoSummarize", true)
        set(v) { prefs.edit().putBoolean("autoSummarize", v).apply(); changed() }

    var themeMode: ThemeMode
        get() = ThemeMode.of(prefs.getString("themeMode", null))
        set(v) { prefs.edit().putString("themeMode", v.key).apply(); changed() }

    var chipOrder: List<String>
        get() = prefs.getString("chipOrder", null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()
        set(v) { prefs.edit().putString("chipOrder", v.joinToString("\n")).apply(); changed() }

    var dynamicColor: Boolean
        get() = prefs.getBoolean("dynamicColor", false)
        set(v) { prefs.edit().putBoolean("dynamicColor", v).apply(); changed() }

    var editTipSeen: Boolean
        get() = prefs.getBoolean("editTipSeen", false)
        set(v) { prefs.edit().putBoolean("editTipSeen", v).apply(); changed() }

    var pinTipSeen: Boolean
        get() = prefs.getBoolean("pinTipSeen", false)
        set(v) { prefs.edit().putBoolean("pinTipSeen", v).apply() }

    var swipeRight: SwipeAction
        get() = SwipeAction.of(prefs.getString("swipeRight", null), SwipeAction.RIGHT)
        set(v) { prefs.edit().putString("swipeRight", v.key).apply(); changed() }

    var swipeLeft: SwipeAction
        get() = SwipeAction.of(prefs.getString("swipeLeft", null), SwipeAction.LEFT)
        set(v) { prefs.edit().putString("swipeLeft", v.key).apply(); changed() }

    var packId: String?
        get() = prefs.getString("packId", null)
        set(v) {
            usePacks(listOfNotNull(packId, v))
            prefs.edit().putString("packId", v).apply()
            changed()
        }

    fun usePacks(ids: List<String>) = prefs.edit().putString("usedPacks", (usedPacks + ids).distinct().joinToString(",")).apply()

    val usedPacks: List<String>
        get() = prefs.getString("usedPacks", null)?.split(',').orEmpty().filter { it.isNotEmpty() }

    var packLostAt: Long
        get() = prefs.getLong("packLostAt", 0L)
        set(v) { prefs.edit().putLong("packLostAt", v).apply() }

    var summaryModel: SummaryModel?
        get() = SummaryModel.byId(prefs.getString("summaryModel", null))
        set(v) { prefs.edit().putString("summaryModel", v?.id).apply(); changed() }

    var useNano: Boolean
        get() = prefs.getBoolean("useNano", true)
        set(v) { prefs.edit().putBoolean("useNano", v).apply(); changed() }

    var aiSearch: Boolean
        get() = prefs.getBoolean("aiSearch", true)
        set(v) { prefs.edit().putBoolean("aiSearch", v).apply(); changed() }

    var aiSearchOfferDone: Boolean
        get() = prefs.getBoolean("aiSearchOfferDone", false)
        set(v) { prefs.edit().putBoolean("aiSearchOfferDone", v).apply(); changed() }

    var disclaimerAccepted: Boolean
        get() = prefs.getBoolean("disclaimerAccepted", false)
        set(v) { prefs.edit().putBoolean("disclaimerAccepted", v).apply(); changed() }

    var lastPhoneState: String
        get() = prefs.getString("lastPhoneState", "IDLE") ?: "IDLE"
        set(v) { prefs.edit().putString("lastPhoneState", v).commit(); changed() }

    var ringingNumber: String?
        get() = prefs.getString("ringingNumber", null)
        set(v) { prefs.edit().putString("ringingNumber", v).commit() }

    var decisionPending: Boolean
        get() = prefs.getBoolean("decisionPending", false)
        set(v) { prefs.edit().putBoolean("decisionPending", v).commit() }

    val decisionToken: Long
        get() = prefs.getLong("decisionToken", 0L)

    @Synchronized
    fun startDecision(): Long {
        val token = decisionToken + 1
        prefs.edit().putLong("decisionToken", token).putBoolean("decisionPending", true).commit()
        return token
    }

    fun decisionOpen(token: Long): Boolean = decisionPending && decisionToken == token

    @Synchronized
    fun claimDecision(token: Long? = null): Boolean {
        if (!decisionPending || (token != null && decisionToken != token)) return false
        decisionPending = false
        return true
    }

    var offhookNumber: String?
        get() = prefs.getString("offhookNumber", null)
        set(v) { prefs.edit().putString("offhookNumber", v).commit() }

    var callDirection: Direction?
        get() = prefs.getString("callDirection", null)?.let { runCatching { Direction.valueOf(it) }.getOrNull() }
        set(v) { prefs.edit().putString("callDirection", v?.name).commit(); changed() }

    val callNumber: String?
        get() = if (callDirection == Direction.INCOMING) ringingNumber else offhookNumber

    val inCall: Boolean
        get() = lastPhoneState == "OFFHOOK" || appCall

    var appCall: Boolean
        get() = prefs.getBoolean("appCall", false)
        set(v) { prefs.edit().putBoolean("appCall", v).commit(); changed() }

    var activeCallId: String?
        get() = prefs.getString("activeCallId", null)
        set(v) { prefs.edit().putString("activeCallId", v).commit(); changed() }
}
