package app.shizutalk.data

import android.content.ContextWrapper
import app.shizutalk.drive.MemoryPrefs
import app.shizutalk.shell.AudioQuality
import app.shizutalk.summary.SummaryModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SettingsResetTest {
    private val store = MemoryPrefs()
    private val rulesStore = MemoryPrefs()
    private val settings = Settings(store)
    private val rules = CallRules(ContextWrapper(null), rulesStore)

    private fun resettable(s: Settings, r: CallRules): List<Any?> = listOf(
        s.recordFormat, s.recordQuality, s.recordMono, s.muteMySide,
        s.playbackBoostDb, s.playbackSpeed, s.skipSilence, s.bothEars, s.evenSides, s.earpieceMode,
        s.notifyOnePerCall, s.notifySaved, s.notifyTranscript, s.notifySummary, s.notifyOffer, s.notifyProblems, s.notifyShizuku, s.notifyUpdate,
        s.autoUpdateCheck,
        s.themeMode, s.dynamicColor,
        s.swipeRight, s.swipeLeft, s.chipOrder, s.autoTranscribe, s.autoSummarize, s.aiSearch,
        r.vibrate,
    )

    private fun kept(s: Settings, r: CallRules): List<Any?> = listOf(
        s.autoRecord, s.recordMode,
        s.autoDeleteDays, s.autoDeleteKeepText, s.binDays,
        s.storageFolder, s.storageFolderSince,
        s.lastUpdateCheck, s.skippedVersion, s.notifiedUpdate,
        s.onboardingDone, s.disclaimerAccepted, s.editTipSeen, s.pinTipSeen,
        s.packId, s.usedPacks, s.packLostAt, s.appCall, s.summaryModel, s.useNano, s.aiSearchOfferDone,
        s.lastPhoneState, s.ringingNumber, s.decisionPending, s.offhookNumber, s.callDirection, s.activeCallId,
        r.floatingButton, r.floatingRight, r.floatingY,
    )

    private fun changeResettable() {
        settings.recordFormat = AudioQuality.MP3
        settings.recordQuality = AudioQuality.HIGH
        settings.recordMono = true
        settings.muteMySide = true
        settings.playbackBoostDb = 6
        settings.playbackSpeed = 1.5f
        settings.skipSilence = true
        settings.bothEars = false
        settings.evenSides = false
        settings.earpieceMode = false
        settings.notifyOnePerCall = false
        settings.notifySaved = false
        settings.notifyTranscript = true
        settings.notifySummary = true
        settings.notifyOffer = false
        settings.notifyProblems = false
        settings.notifyShizuku = false
        settings.notifyUpdate = false
        settings.autoUpdateCheck = false
        settings.themeMode = ThemeMode.DARK
        settings.dynamicColor = true
        settings.swipeRight = SwipeAction.SHARE
        settings.swipeLeft = SwipeAction.OFF
        settings.chipOrder = listOf("pinned", "all")
        settings.autoTranscribe = false
        settings.autoSummarize = false
        settings.aiSearch = false
        rules.vibrate = true
    }

    private fun changeKept() {
        settings.autoRecord = AutoRecord(contactsIn = true, othersOut = true, hiddenIn = true)
        settings.autoDeleteDays = 30
        settings.autoDeleteKeepText = false
        settings.binDays = 7
        settings.storageFolder = "content://folder"
        settings.storageFolderSince = 1234L
        settings.lastUpdateCheck = 5678L
        settings.skippedVersion = "2.1"
        settings.notifiedUpdate = "2.2"
        settings.onboardingDone = true
        settings.disclaimerAccepted = true
        settings.editTipSeen = true
        settings.pinTipSeen = true
        settings.packId = "whisper-base"
        settings.packLostAt = 1234L
        settings.summaryModel = SummaryModel.QWEN
        settings.useNano = false
        settings.aiSearchOfferDone = true
        settings.lastPhoneState = "OFFHOOK"
        settings.ringingNumber = "+15550100"
        settings.decisionPending = true
        settings.offhookNumber = "+15550101"
        settings.callDirection = Direction.INCOMING
        settings.activeCallId = "call-1"
        settings.appCall = true
        rulesStore.values[RuleList.ALWAYS.name] = """[{"number":"+15550102","name":"Dana"}]"""
        rulesStore.values[RuleList.NEVER.name] = """[{"number":"+15550103"}]"""
        rules.floatingButton = true
        rules.floatingRight = false
        rules.floatingY = 0.7f
    }

    @Test
    fun resetPutsTheResetSettingsBackToTheirDefaults() {
        val defaults = resettable(Settings(MemoryPrefs()), CallRules(ContextWrapper(null), MemoryPrefs()))
        changeResettable()
        changeKept()
        val changed = resettable(settings, rules)
        changed.indices.forEach { assertNotEquals("value $it was not changed by the test", defaults[it], changed[it]) }

        settings.resetToDefaults(rules)

        assertEquals(defaults, resettable(settings, rules))
    }

    @Test
    fun resetKeepsCallsRulesStorageAndInternalState() {
        val defaults = kept(Settings(MemoryPrefs()), CallRules(ContextWrapper(null), MemoryPrefs()))
        changeKept()
        changeResettable()
        val before = kept(settings, rules)
        before.indices.forEach { assertNotEquals("value $it was not changed by the test", defaults[it], before[it]) }

        val storedBefore = HashMap(store.values)
        val rulesBefore = HashMap(rulesStore.values)

        settings.resetToDefaults(rules)

        assertEquals(before, kept(settings, rules))
        assertEquals(storedBefore - Settings.RESET_KEYS.toSet(), store.values)
        assertEquals(rulesBefore - "vibrate", rulesStore.values)
    }

    @Test
    fun theResetListIsExactlyTheKeysTheResetSettingsWrite() {
        changeResettable()
        assertEquals(Settings.RESET_KEYS.toSet(), store.values.keys)
        assertEquals(Settings.RESET_KEYS.size, Settings.RESET_KEYS.toSet().size)
    }

    @Test
    fun resetTellsObserversSomethingChanged() {
        val version = settings.version.value
        settings.resetToDefaults(rules)
        assertNotEquals(version, settings.version.value)
    }
}
