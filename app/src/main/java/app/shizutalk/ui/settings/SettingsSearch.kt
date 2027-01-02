@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.shizutalk.ui.settings

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.shizutalk.R
import app.shizutalk.search.RecentSearches
import app.shizutalk.search.SettingDoc
import app.shizutalk.search.SettingsMatch
import app.shizutalk.ui.Symbols
import app.shizutalk.ui.animatedSegmentShape
import app.shizutalk.ui.segmentOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

private const val FLASH = 0.2f

class SettingEntry(
    val page: SettingsPage,
    @StringRes val title: Int,
    @StringRes val summary: Int? = null,
    @StringRes val section: Int? = null,
    val keywords: List<Int> = emptyList(),
    val fallbacks: List<Int> = emptyList(),
    val isPage: Boolean = false,
) {
    fun anchors(resources: Resources): List<String> =
        if (isPage) emptyList() else (listOf(title) + fallbacks + listOfNotNull(section)).distinct().map(resources::getString)
}

private fun page(page: SettingsPage) = SettingEntry(page, page.title, isPage = true)

val settingsIndex: List<SettingEntry> = run {
    val rec = SettingsPage.RECORDING
    val sto = SettingsPage.STORAGE
    val tra = SettingsPage.TRANSCRIPTS
    val sum = SettingsPage.SUMMARIES
    val not = SettingsPage.NOTIFICATIONS
    val app = SettingsPage.APPEARANCE
    val pri = SettingsPage.PRIVACY
    val set = SettingsPage.SETUP
    val abo = SettingsPage.ABOUT
    val drive = listOf(R.string.drive_backup, R.string.drive_connect)
    listOf(
        page(rec),
        SettingEntry(rec, R.string.rec_auto_contacts, R.string.rec_auto_contacts_hint, R.string.rec_auto_section, listOf(R.string.rec_incoming, R.string.rec_outgoing)),
        SettingEntry(rec, R.string.rec_auto_others, R.string.rec_auto_others_hint, R.string.rec_auto_section, listOf(R.string.rec_incoming, R.string.rec_outgoing)),
        SettingEntry(rec, R.string.rec_auto_hidden, R.string.rec_auto_hidden_hint, R.string.rec_auto_section),
        SettingEntry(rec, R.string.rec_exceptions_section, R.string.rec_exceptions_hint, keywords = listOf(R.string.rec_add_contact, R.string.rec_add_number, R.string.rules_always, R.string.rules_never)),
        SettingEntry(
            SettingsPage.CALL_APPS, R.string.call_apps_title, R.string.call_apps_hint,
            keywords = listOf(R.string.call_apps_list, R.string.call_apps_section, R.string.call_apps_brands), isPage = true,
        ),
        SettingEntry(rec, R.string.rec_offer_title, R.string.rec_offer_hint, R.string.rec_manual_section),
        SettingEntry(rec, R.string.floating_title, R.string.floating_hint, R.string.rec_manual_section),
        SettingEntry(
            rec, R.string.quality_title, section = R.string.settings_audio,
            keywords = listOf(
                R.string.quality_format, R.string.quality_level, R.string.quality_channels,
                R.string.format_opus, R.string.format_aac, R.string.format_mp3, R.string.channels_mono, R.string.channels_stereo,
            ),
        ),
        SettingEntry(rec, R.string.mute_side_title, R.string.mute_side_hint, R.string.settings_audio),
        SettingEntry(rec, R.string.vibrate_title, R.string.vibrate_hint, R.string.settings_audio),
        page(sto),
        SettingEntry(sto, R.string.storage_used, keywords = listOf(R.string.space_transcript_models, R.string.space_summary_models)),
        SettingEntry(sto, R.string.auto_delete_title, R.string.auto_delete_pinned, R.string.settings_recordings),
        SettingEntry(sto, R.string.auto_delete_keep_text, R.string.auto_delete_keep_text_hint, R.string.settings_recordings, fallbacks = listOf(R.string.auto_delete_title)),
        SettingEntry(sto, R.string.bin_open, section = R.string.recycle_bin),
        SettingEntry(sto, R.string.bin_auto_title, section = R.string.recycle_bin),
        SettingEntry(
            sto, R.string.storage_place_title, R.string.storage_place_app_summary, R.string.storage_place_section,
            listOf(R.string.storage_place_folder, R.string.storage_place_folder_hint),
        ),
        SettingEntry(sto, R.string.storage_change_folder, section = R.string.storage_place_section, fallbacks = listOf(R.string.storage_place_title)),
        SettingEntry(sto, R.string.drive_connect, R.string.drive_connect_hint, R.string.drive_section),
        SettingEntry(sto, R.string.drive_backup, R.string.drive_backup_hint, R.string.drive_section, fallbacks = listOf(R.string.drive_connect)),
        SettingEntry(sto, R.string.drive_wifi, section = R.string.drive_section, fallbacks = drive),
        SettingEntry(sto, R.string.drive_charging, section = R.string.drive_section, fallbacks = drive),
        SettingEntry(sto, R.string.drive_pinned, R.string.drive_pinned_hint, R.string.drive_section, fallbacks = drive),
        SettingEntry(sto, R.string.drive_on_phone, section = R.string.drive_section, keywords = listOf(R.string.drive_keep, R.string.drive_remove), fallbacks = drive),
        SettingEntry(sto, R.string.drive_now, section = R.string.drive_section, fallbacks = drive),
        SettingEntry(sto, R.string.drive_restore, R.string.drive_restore_hint, R.string.drive_section, fallbacks = listOf(R.string.drive_connect)),
        SettingEntry(sto, R.string.import_title, R.string.import_hint, R.string.import_section),
        page(tra),
        SettingEntry(tra, R.string.auto_transcribe, R.string.auto_transcribe_hint),
        SettingEntry(tra, R.string.language_packs, R.string.language_packs_note),
        page(sum),
        SettingEntry(sum, R.string.auto_summarize, R.string.auto_summarize_hint),
        SettingEntry(sum, R.string.nano_title, fallbacks = listOf(R.string.local_model_title)),
        SettingEntry(sum, R.string.local_model_title, keywords = listOf(R.string.summary_model_gemma, R.string.summary_model_qwen)),
        SettingEntry(SettingsPage.AI_SEARCH, R.string.ai_search_title, R.string.ai_search_hint, isPage = true),
        SettingEntry(SettingsPage.AI_SEARCH, R.string.ai_search_model, R.string.ai_search_model_note),
        page(not),
        SettingEntry(not, R.string.notify_one, R.string.notify_one_hint),
        SettingEntry(not, R.string.notify_saved, R.string.notify_saved_hint, R.string.notify_about),
        SettingEntry(not, R.string.notify_transcript, section = R.string.notify_about),
        SettingEntry(not, R.string.notify_summary, section = R.string.notify_about),
        SettingEntry(not, R.string.notify_offer, R.string.notify_offer_hint, R.string.notify_about),
        SettingEntry(not, R.string.notify_problems, R.string.notify_problems_hint, R.string.notify_about),
        SettingEntry(not, R.string.notify_update, R.string.notify_update_hint, R.string.notify_about),
        SettingEntry(not, R.string.notify_shizuku, R.string.notify_shizuku_hint, R.string.notify_about, fallbacks = listOf(R.string.notify_built_in)),
        SettingEntry(not, R.string.notify_system, R.string.notify_system_hint, R.string.settings_android),
        page(app),
        SettingEntry(app, R.string.appearance_theme, R.string.theme_system_hint, keywords = listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark)),
        SettingEntry(app, R.string.appearance_dynamic, R.string.appearance_dynamic_hint),
        SettingEntry(app, R.string.app_language),
        SettingEntry(app, R.string.swipe_right, section = R.string.swipe_section),
        SettingEntry(app, R.string.swipe_left, section = R.string.swipe_section),
        page(pri),
        SettingEntry(pri, R.string.lock_title, R.string.lock_hint),
        SettingEntry(pri, R.string.lock_after, fallbacks = listOf(R.string.lock_title)),
        SettingEntry(pri, R.string.hide_recents, R.string.hide_recents_hint),
        page(set),
        SettingEntry(set, R.string.section_shizuku, fallbacks = listOf(R.string.access_title)),
        SettingEntry(set, R.string.access_title, keywords = listOf(R.string.way_built_in, R.string.section_shizuku)),
        SettingEntry(set, R.string.setup_open),
        SettingEntry(set, R.string.check_title, R.string.check_text),
        SettingEntry(set, R.string.reset_settings, R.string.reset_settings_hint),
        page(abo),
        SettingEntry(abo, R.string.about_version, R.string.update_check),
        SettingEntry(abo, R.string.update_auto, R.string.update_auto_hint),
        SettingEntry(abo, R.string.about_updates, R.string.about_updates_hint),
        SettingEntry(abo, R.string.intro_replay, R.string.intro_replay_hint, R.string.settings_more),
        SettingEntry(abo, R.string.about_licenses, R.string.about_licenses_hint, R.string.settings_more),
        SettingEntry(abo, R.string.about_credits, R.string.about_credits_text, R.string.settings_more),
        SettingEntry(abo, R.string.about_privacy, R.string.about_privacy_text, R.string.settings_good_to_know),
        SettingEntry(abo, R.string.about_law, R.string.about_law_text, R.string.settings_good_to_know),
    )
}

private sealed interface Shown {
    data class Recent(val items: List<String>) : Shown
    data object Start : Shown
    data object None : Shown
    data class Results(val docs: List<SettingDoc>) : Shown
}

object SettingsSearch {
    val query = mutableStateOf("")
    private var target: SettingEntry? = null

    fun start() {
        query.value = ""
    }

    fun aim(entry: SettingEntry) {
        target = entry
    }

    fun take(page: SettingsPage): SettingEntry? {
        val found = target?.takeIf { it.page == page }
        target = null
        return found
    }
}

@Stable
class SettingsFocus(val anchors: List<String>) {
    val rows = HashMap<String, LayoutCoordinates>()
    var lit by mutableStateOf<String?>(null)
    val flash = Animatable(0f)

    suspend fun reveal(scroll: ScrollState, content: () -> LayoutCoordinates?, settled: () -> Boolean, motion: MotionScheme) {
        withFrameNanos { }
        val box = content()?.takeIf { it.isAttached } ?: return
        val anchor = anchors.firstOrNull { rows[it]?.isAttached == true } ?: return
        val y = box.localPositionOf(rows.getValue(anchor), Offset.Zero).y
        scroll.scrollTo((y - scroll.viewportSize * 0.3f).roundToInt().coerceIn(0, scroll.maxValue))
        snapshotFlow { settled() }.first { it }
        lit = anchor
        flash.animateTo(1f, motion.fastEffectsSpec())
        delay(450)
        flash.animateTo(0f, motion.slowEffectsSpec())
        lit = null
    }
}

val LocalSettingsFocus = staticCompositionLocalOf<SettingsFocus?> { null }

@Composable
fun Modifier.settingAnchor(title: String): Modifier {
    val focus = LocalSettingsFocus.current ?: return this
    if (title !in focus.anchors) return this
    val color = MaterialTheme.colorScheme.primary
    return this
        .onGloballyPositioned { focus.rows[title] = it }
        .drawWithContent {
            drawContent()
            if (focus.lit == title) {
                val a = focus.flash.value
                if (a > 0f) drawRect(color, alpha = FLASH * a)
            }
        }
}

@Composable
private fun rememberSettingDocs(): List<SettingDoc> {
    val resources = LocalResources.current
    val configuration = LocalConfiguration.current
    return remember(resources, configuration) {
        settingsIndex.mapIndexed { i, e ->
            SettingDoc(
                id = i,
                title = resources.getString(e.title),
                summary = e.summary?.let(resources::getString),
                page = resources.getString(e.page.title),
                section = e.section?.let(resources::getString),
                keywords = e.keywords.map(resources::getString),
            )
        }
    }
}

@Composable
fun SettingsSearchScreen(onOpen: (SettingEntry) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val recent = remember { RecentSearches.get(context) }
    val history by recent.items.collectAsState()
    var query by SettingsSearch.query
    var field by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    val docs = rememberSettingDocs()
    val results = remember(query, docs) { SettingsMatch.search(docs, query) }
    fun type(text: String) {
        field = TextFieldValue(text, TextRange(text.length))
        query = text
    }

    Surface(Modifier.fillMaxSize(), color = pageColor()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(shapes = IconButtonDefaults.shapes(), onClick = onClose) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.search_close))
                }
                Row(
                    Modifier.weight(1f).height(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Symbols.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f)) {
                        if (field.text.isEmpty()) {
                            Text(
                                stringResource(R.string.settings_search_open),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = field,
                            onValueChange = {
                                field = it.copy(text = it.text.take(100))
                                query = field.text
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                if (results.isNotEmpty()) recent.add(query)
                                keyboard?.hide()
                            }),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    }
                    if (field.text.isNotEmpty()) {
                        IconButton(shapes = IconButtonDefaults.shapes(), onClick = { type(""); focus.requestFocus() }) {
                            Icon(Symbols.Close, contentDescription = stringResource(R.string.search_clear), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            val bottom = WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues().calculateBottomPadding()
            val listPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottom + 16.dp)
            val shown = when {
                query.isBlank() && history.isNotEmpty() -> Shown.Recent(history)
                query.isBlank() -> Shown.Start
                results.isEmpty() -> Shown.None
                else -> Shown.Results(results)
            }
            val motion = MaterialTheme.motionScheme
            AnimatedContent(targetState = shown, contentKey = { it::class }, label = "settingsSearch") { state ->
                when (state) {
                    is Shown.Recent -> LazyColumn(contentPadding = listPadding, modifier = Modifier.fillMaxSize()) {
                        val items = state.items
                        item(key = "recentHeader") {
                            Row(Modifier.animateItem(fadeInSpec = motion.defaultEffectsSpec(), placementSpec = motion.defaultSpatialSpec(), fadeOutSpec = motion.fastEffectsSpec()).fillMaxWidth().padding(start = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.settings_search_recent),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { recent.clear() }) { Text(stringResource(R.string.search_clear)) }
                            }
                        }
                        itemsIndexed(items, key = { _, it -> "recent:$it" }) { index, text ->
                            RecentRow(
                                text, animatedSegmentShape(segmentOf(index, items.size), instant = false),
                                Modifier.animateItem(fadeInSpec = motion.defaultEffectsSpec(), placementSpec = motion.defaultSpatialSpec(), fadeOutSpec = motion.fastEffectsSpec()),
                            ) { type(text) }
                        }
                    }
                    Shown.Start -> SearchNote(stringResource(R.string.settings_search_start), stringResource(R.string.settings_search_start_text))
                    Shown.None -> SearchNote(stringResource(R.string.settings_search_none), stringResource(R.string.settings_search_none_text))
                    is Shown.Results -> LazyColumn(contentPadding = listPadding, verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxSize()) {
                        val docs = state.docs
                        itemsIndexed(docs, key = { _, it -> it.id }) { index, doc ->
                            val entry = settingsIndex[doc.id]
                            val place = if (entry.isPage) stringResource(entry.page.parent?.title ?: R.string.settings_title)
                            else listOfNotNull(doc.page, doc.section?.takeIf { it != doc.title }).joinToString(" · ")
                            ResultRow(
                                entry.page, doc.title, place, animatedSegmentShape(segmentOf(index, docs.size), instant = false),
                                Modifier.animateItem(fadeInSpec = motion.defaultEffectsSpec(), placementSpec = motion.defaultSpatialSpec(), fadeOutSpec = motion.fastEffectsSpec()),
                            ) {
                                recent.add(query)
                                keyboard?.hide()
                                SettingsSearch.aim(entry)
                                onOpen(entry)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentRow(text: String, shape: Shape, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().padding(bottom = 2.dp).clip(shape).background(tileColor()).clickable(onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 16.dp))
    }
}

@Composable
private fun ResultRow(page: SettingsPage, title: String, place: String, shape: Shape, modifier: Modifier, onClick: () -> Unit) {
    val (container, onContainer) = page.colors()
    Row(
        modifier.fillMaxWidth().clip(shape).background(tileColor()).clickable(onClick = onClick)
            .heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(container, CircleShape), contentAlignment = Alignment.Center) {
            Icon(page.icon, contentDescription = null, tint = onContainer, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(place, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SearchNote(title: String, text: String) {
    Column(
        Modifier.fillMaxWidth().padding(top = 56.dp, start = 32.dp, end = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(72.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Symbols.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(32.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
