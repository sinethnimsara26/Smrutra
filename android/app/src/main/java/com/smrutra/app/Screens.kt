package com.smrutra.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.json.JSONArray

@Composable
internal fun SmrutraScreen(
    app: AppController,
    importPack: () -> Unit,
    importBackup: () -> Unit,
    export: () -> Unit,
) {
    MaterialTheme(colorScheme = IdentityColors) {
        val library = app.library
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(app.snackbar) },
            bottomBar = {
                if (WindowInsets.ime.getBottom(LocalDensity.current) == 0 && app.page in listOf(Page.Today, Page.Library, Page.Progress, Page.Settings)) {
                    Column(Modifier.navigationBarsPadding()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        val destinations = listOf(Page.Today to R.drawable.ic_today, Page.Library to R.drawable.ic_book,
                                Page.Progress to R.drawable.ic_progress, Page.Settings to R.drawable.ic_settings)
                        destinations.chunked(if (LocalConfiguration.current.screenWidthDp < 480 && LocalDensity.current.fontScale >= 1.4f) 2 else 4).forEach { row ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                                row.forEach { (page, icon) ->
                                TextButton(contentPadding = androidx.compose.foundation.layout.PaddingValues(2.dp), onClick = { app.navigate(page) }, enabled = !app.busy,
                                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).semantics { role = Role.Tab; selected = app.page == page }) {
                                    val color = if (app.page == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = color)
                                        Text(page.name, fontWeight = if (app.page == page) FontWeight.Bold else FontWeight.Normal, color = color)
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            },
        ) { insets ->
            Box(Modifier.fillMaxSize().padding(insets).imePadding()) {
                when (app.page) {
                    Page.Today -> Today(app, library, importPack)
                    Page.Library -> LibraryScreen(app, library, importPack)
                    Page.Progress -> PaddedPage { ProgressContent(library, localDay(app.now)) }
                    Page.Settings -> Preferences(app, library, importBackup, export)
                    Page.Study -> androidx.compose.runtime.key(app.card?.eventId, app.card?.feedback != null) { Study(app) }
                    Page.Summary -> Summary(app)
                    Page.Auxiliary -> AuxiliaryScreen(app)
                }
            }
        }
        app.pendingImport?.let { preview ->
            AlertDialog(
                onDismissRequest = { if (!app.busy) app.pendingImport = null },
                title = { Text("Import preview") },
                text = { Text("${preview.added} new · ${preview.updated} updated · ${preview.unchanged} unchanged. Existing review history is kept.") },
                confirmButton = { TextButton(onClick = { app.apply(preview) }, enabled = !app.busy) { Text("Apply import") } },
                dismissButton = { TextButton(onClick = { app.pendingImport = null }, enabled = !app.busy) { Text("Cancel") } },
            )
        }
        app.pendingRestore?.let { preview ->
            AlertDialog(
                onDismissRequest = { if (!app.busy) app.pendingRestore = null },
                title = { Text("Replace local library?") },
                text = { Text("This verified backup contains ${preview.events.size} reviews. Restoring replaces the current content, review history and settings on this device.") },
                confirmButton = { TextButton(onClick = { app.restore(preview) }, enabled = !app.busy) { Text("Replace and restore") } },
                dismissButton = { TextButton(onClick = { app.pendingRestore = null }, enabled = !app.busy) { Text("Keep current data") } },
            )
        }
    }
}

@Composable
private fun PaddedPage(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.semantics { heading() })
}

@Composable
private fun Secondary(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Panel(edge: Color = GlassEdge, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), border = androidx.compose.foundation.BorderStroke(1.dp, edge), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.glassHighlight().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun Action(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, enabled = enabled,
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(disabledContentColor = Color(0xFFBAC9CE)),
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text(label) }
}

@Composable
private fun Alternative(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(label) }
}

@Composable
private fun Today(app: AppController, library: Library?, importPack: () -> Unit) = PaddedPage {
    Heading("स्मृत्र")
    if (library == null) {
        Secondary(if (app.busy) "Opening your library…" else "The library couldn't open.")
        Alternative("Retry", !app.busy) { app.run { app.reload() } }
    } else if (library.items.isEmpty()) {
        Panel {
            Text("Start your vocabulary library", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            GuideNote(guides[0], reducedMotion = library.settings.reducedMotion)
            Secondary("Import a vocabulary pack or try the included sample.")
            Action("Import a pack", !app.busy, importPack)
            Alternative("Open sample pack", !app.busy) { app.loadDemo() }
            Alternative("Open learning sample", !app.busy) { app.loadDemo(learning = true) }
        }
    } else {
        val plan = library.training(app.now, localDay(app.now))
        val due = plan.due
        val fresh = plan.fresh
        val day = localDay(app.now)
        val done = library.done(day)
        val fraction = (done.toFloat() / library.settings.dailyGoal).coerceAtMost(1f)
        Panel {
            Text("Daily goal", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("$done of ${library.settings.dailyGoal} items practiced", style = MaterialTheme.typography.bodyLarge)
            val progress = if (library.settings.reducedMotion) fraction else animateFloatAsState(fraction, label = "Daily goal").value
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Daily goal progress" })
            Text("${library.streak(day)}-day streak · Level ${library.progression.level} · ${library.xp()} XP", color = IdentityAmber, style = MaterialTheme.typography.bodyLarge)
        }
        Panel {
            Text("${due.size} due · ${fresh.size} new", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            when {
                plan.primary.isNotEmpty() -> Action(if (due.isNotEmpty()) "Review due items" else "Study new items", !app.busy) {
                    app.start(plan.primary, Page.Today)
                }
                fresh.isNotEmpty() -> {
                    Secondary("Daily goal complete")
                    Alternative("Choose extra practice", !app.busy) { app.navigate(Page.Library) }
                }
                else -> Secondary("You're caught up. Reviews appear here when ready.")
            }
        }
        Alternative("Import a pack", !app.busy, importPack)
    }
}

@Composable
private fun LibraryScreen(app: AppController, library: Library?, importPack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var details by rememberSaveable { mutableStateOf<String?>(null) }
    var deck by rememberSaveable { mutableStateOf<String?>(null) }
    var state by rememberSaveable { mutableStateOf("All") }
    var stateMenu by remember { mutableStateOf(false) }
    var querySettled by remember { mutableStateOf(query) }
    androidx.compose.runtime.LaunchedEffect(query) {
        kotlinx.coroutines.delay(150)
        querySettled = query.trim()
    }
    val decks = remember(library?.items) { library?.items.orEmpty().groupBy(Item::language).toSortedMap() }
    val words = remember(library?.items) {
        library?.items.orEmpty().groupBy { it.language to it.form }.values.associateBy { it.first().id }
    }
    val search = remember(words, library?.catalog) {
        words.mapValues { (_, senses) -> senses.joinToString("\n") { sense ->
            val tags = library?.senseMetadata?.get(sense.id)?.optJSONArray("tags")
            val labels = if (tags == null) "" else (0 until tags.length()).joinToString(" ") { tags.getString(it) }
            "${sense.form} ${sense.meaning} ${sense.language} ${sense.partOfSpeech} $labels"
        } }
    }
    fun status(item: Item): String = library?.memories?.get(item.id)?.let {
        if (it.due <= app.now) "Due" else "Scheduled"
    } ?: "New"
    val items = remember(words, search, deck, querySettled, state, library?.memories, app.now) {
        words.values.filter { senses ->
            (deck == null || deck == senses.first().language) &&
                (state == "All" || senses.any { status(it) == state }) &&
                search.getValue(senses.first().id).contains(querySettled, ignoreCase = true)
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Spacer(Modifier.heightIn(min = 12.dp))
            Heading("Library")
        }
        item { Alternative("Import a pack", !app.busy, importPack) }
        if (deck == null && decks.size > 1) {
            items(decks.entries.toList(), key = { it.key }) { (language, cards) ->
                val name = java.util.Locale.forLanguageTag(language).getDisplayLanguage(java.util.Locale.ENGLISH)
                Alternative("${name.ifBlank { language }} deck (${cards.size})") { deck = language }
            }
        } else if (deck != null) {
            item { Alternative("All decks") { deck = null } }
            val fresh = library?.newItems().orEmpty().filter { it.language == deck }
            if (fresh.isNotEmpty()) item { Action("Study new items in this deck", !app.busy) { app.start(fresh.take(library?.settings?.dailyGoal ?: 5), Page.Library) } }
        }
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                label = { Text("Search words, meanings, tags or POS") }, singleLine = true)
            Box {
                OutlinedButton(onClick = { stateMenu = true }) { Text("Status · $state") }
                DropdownMenu(expanded = stateMenu, onDismissRequest = { stateMenu = false }) {
                    listOf("All", "New", "Due", "Scheduled").forEach { option ->
                        DropdownMenuItem(text = { Text(option) }, onClick = { state = option; stateMenu = false })
                    }
                }
            }
        }
        if (items.isEmpty()) item { Secondary(if (query.isBlank()) "Your library is empty." else "No matching items.") }
        items(items, key = { it.first().id }) { senses ->
            val first = senses.first()
            val due = senses.count { (library?.memories?.get(it.id)?.due ?: Long.MAX_VALUE) <= app.now }
            val fresh = senses.count { library?.memories?.containsKey(it.id) != true }
            Card(Modifier.fillMaxWidth().clickable { details = first.id }.heightIn(min = 56.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(first.form, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Secondary(if (senses.size == 1) first.meaning else "${senses.size} meanings")
                    Secondary("$fresh new · $due due · ${senses.size - fresh - due} scheduled")
                }
            }
        }
        item { Spacer(Modifier.heightIn(min = 12.dp)) }
    }
    details?.let(words::get)?.let { senses ->
        AlertDialog(onDismissRequest = { details = null }, title = { Text(senses.first().form) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                senses.forEach { sense ->
                    Text(sense.meaning, style = MaterialTheme.typography.titleMedium)
                    Secondary(listOf(sense.language, sense.partOfSpeech).filter { it.isNotBlank() }.joinToString(" · "))
                    Secondary(status(sense))
                    Alternative("Practice recall") {
                        details = null
                        app.startAuxiliary(sense, org.json.JSONObject(), org.json.JSONObject().put("type", "recall"))
                    }
                    val metadata = library?.senseMetadata?.get(sense.id)
                    val lesson = metadata?.optJSONObject("learning")
                    lesson?.optString("usage")?.takeIf(String::isNotBlank)?.let { Secondary(it) }
                    metadata?.optJSONArray("variants")?.let { values ->
                        if (values.length() > 0) Secondary("Accepted forms · " +
                            (0 until values.length()).joinToString(", ") { values.getString(it) })
                    }
                    lesson?.optJSONArray("exercises")?.objects()?.forEach { exercise ->
                        Alternative(if (exercise.getString("type") == "cloze") "Fill the blank" else "Compare words") {
                            details = null
                            app.startAuxiliary(sense, lesson, exercise)
                        }
                    }
                    val examples = JSONArray(sense.examples)
                    repeat(examples.length()) { Secondary(examples.getString(it)) }
                    if (sense != senses.last()) HorizontalDivider()
                }
            }
        }, confirmButton = { TextButton(onClick = { details = null }) { Text("Close") } })
    }
}

@Composable
private fun Preferences(app: AppController, library: Library?, importBackup: () -> Unit, export: () -> Unit) = PaddedPage {
    Heading("Settings")
    val settings = library?.settings ?: return@PaddedPage
    Panel {
        Text("Daily goal · ${settings.dailyGoal} items", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { app.preferences(settings.copy(dailyGoal = settings.dailyGoal - 1)) },
                enabled = !app.busy && settings.dailyGoal > 1, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Fewer") }
            OutlinedButton(onClick = { app.preferences(settings.copy(dailyGoal = settings.dailyGoal + 1)) },
                enabled = !app.busy && settings.dailyGoal < 30, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("More") }
        }
        PreferenceSwitch("Reduce motion", settings.reducedMotion, !app.busy) { app.preferences(settings.copy(reducedMotion = it)) }
        PreferenceSwitch("Haptic feedback", settings.haptics, !app.busy) { app.preferences(settings.copy(haptics = it)) }
        PreferenceSwitch("Sound effects", app.soundEnabled, !app.busy) { app.setSound(it) }
        if (app.soundEnabled) {
            Text("Sound volume · ${(app.soundVolume * 100).toInt()}%")
            androidx.compose.material3.Slider(value = app.soundVolume, onValueChange = app::updateSoundVolume,
                modifier = Modifier.semantics { contentDescription = "Sound volume" }, steps = 9)
        }
    }
    Panel {
        Text("स्मृत्र (Smṛtra)", color = IdentitySky, style = MaterialTheme.typography.titleMedium)
        Alternative("Open learning sample", !app.busy) { app.loadDemo(learning = true) }
        Text("Library backup", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Alternative("Export backup", !app.busy && library.items.isNotEmpty(), export)
        Alternative("Restore backup", !app.busy, importBackup)
    }
}

@Composable
private fun PreferenceSwitch(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
        .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked, null, enabled = enabled,
            modifier = Modifier.clearAndSetSemantics {})
    }
}

@Composable
private fun Study(app: AppController) = PaddedPage {
    val card = app.card ?: return@PaddedPage
    val keyboard = LocalSoftwareKeyboardController.current
    TextButton(onClick = { app.leaveStudy() }, enabled = !app.busy, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("End session")
    }
    Heading(if (card.rehearsal) "Practice the word" else "Recall the word")
    Secondary("Item ${app.sessionSize - app.queue.size + 1} of ${app.sessionSize} · ${card.item.language}")
    val completed = app.sessionSize - app.queue.size + if (card.saved) 1 else 0
    val fraction = completed.toFloat() / app.sessionSize.coerceAtLeast(1)
    val progress = if (app.library?.settings?.reducedMotion == true) fraction else
        animateFloatAsState(fraction, label = "Session progress").value
    LinearProgressIndicator(progress = { progress },
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Session progress" })
    Panel {
        if (card.item.partOfSpeech.isNotBlank()) Secondary(card.item.partOfSpeech)
        Text(card.item.meaning, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (card.hintText.isNotEmpty()) {
            Text("Clue · " + card.hintText.replace("＿", "＿\u2009"), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (card.feedback == null && WindowInsets.ime.getBottom(LocalDensity.current) == 0) {
                GuideNote(guides[1], Expressions.forFeedback(FeedbackEvent.Hint),
                    app.library?.settings?.reducedMotion == true, "Use the clue to try the word.")
            }
        }
    }
    val feedback = card.feedback
    if (feedback == null) {
        val submit = {
            keyboard?.hide()
            app.checkAnswer()
        }
        OutlinedTextField(card.answer, { if (it.length <= 512) app.card = card.copy(answer = it) },
            Modifier.fillMaxWidth(), label = { Text("Your answer") }, singleLine = true, enabled = !app.busy,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onDone = { if (card.answer.isNotBlank() && !app.busy) submit() }))
        Action("Check answer", card.answer.isNotBlank() && !app.busy, submit)
        if (card.hintLevel < 2) Alternative(if (card.hintLevel == 0) "Show word length" else "Show letter clues", !app.busy) { app.hint() }
        Alternative("Reveal answer", !app.busy) { keyboard?.hide(); app.checkAnswer(true) }
    } else {
        val correct = feedback.getBoolean("correct") && !card.revealed
        val tone = if (!correct) MaterialTheme.colorScheme.error else if (card.hintLevel > 0) IdentityAmber else IdentitySuccess
        var settled by remember { mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(Unit) { settled = true }
        val edge = if (app.library?.settings?.reducedMotion == true) tone else
            androidx.compose.animation.animateColorAsState(if (settled) tone else GlassEdge, label = "Feedback accent").value
        Panel(edge) {
            Text(if (card.revealed) "Answer revealed" else if (!correct) "Not quite" else if (card.rehearsal) "Practice complete" else if (card.hintLevel > 0) "Correct with a clue" else "Correct",
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                color = tone,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Text("Answer · " + feedback.getString("answer"), style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (!feedback.isNull("usage")) Secondary(feedback.getString("usage"))
            if (feedback.optBoolean("known_contrast")) Secondary("That is a related word. This sense asks for the target shown above.")
            val examples = feedback.getJSONArray("examples")
            repeat(examples.length()) { Secondary("Example · " + examples.getString(it)) }
            if (WindowInsets.ime.getBottom(LocalDensity.current) == 0 && card.saved) {
                val event = when {
                    !correct -> FeedbackEvent.Missed
                    card.hintLevel > 0 || card.rehearsal -> FeedbackEvent.Assisted
                    else -> FeedbackEvent.Correct
                }
                GuideNote(if (event == FeedbackEvent.Correct) guides[0] else guides[1],
                    Expressions.forFeedback(event), app.library?.settings?.reducedMotion == true,
                    when (event) {
                        FeedbackEvent.Missed -> "You can try this word again in review."
                        FeedbackEvent.Assisted -> "You found the word with support."
                        else -> "You recalled it without a clue."
                    })
            }
        }
        when {
            card.saved && !card.rehearsal && (!correct || card.hintLevel > 0) -> {
                Alternative("Practice once more", !app.busy) { app.retryUnaided() }
                Action("Next item", !app.busy) { app.advance() }
            }
            card.saved -> Action(if (app.queue.size == 1) "Finish session" else "Next item", !app.busy) { app.advance() }
            !correct || card.hintLevel > 0 || card.rehearsal -> Action("Save and continue", !app.busy) { app.rate(if (correct) "good" else "again") }
            else -> {
                Secondary("How easily did you recall it?")
                listOf(listOf("Again", "Hard"), listOf("Good", "Easy")).forEach { ratings ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ratings.forEach { rating ->
                            Button(onClick = {
                                app.rate(rating.lowercase(java.util.Locale.ROOT))
                            }, enabled = !app.busy, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(rating) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Summary(app: AppController) = PaddedPage {
    Heading("Session complete")
    GuideNote(guides[0], Expressions.forFeedback(FeedbackEvent.Complete), app.library?.settings?.reducedMotion == true,
        "Your reviews are saved.")
    Panel {
        Text("${app.results.total} reviews", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Secondary("${app.results.correct} correct without clues")
        Secondary("${app.results.assisted} correct with support")
        Secondary("${app.results.missed} missed or rated Again")
    }
    Action("Back to today") { app.page = Page.Today }
}
