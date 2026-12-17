package com.smrutra.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.json.JSONArray

private val waterfrontPrompt = Regex("\\b(beach|swim|swimming|swimsuit|poolside)\\b", RegexOption.IGNORE_CASE)

@Composable
internal fun SmrutraScreen(
    app: AppController,
    importPack: () -> Unit,
    importBackup: () -> Unit,
    export: () -> Unit,
) {
    MaterialTheme(colorScheme = IdentityColors, typography = IdentityTypography) {
        LivingGlass(app.library?.settings?.reducedMotion == true,
            retained = app.page in setOf(Page.Study, Page.Rating, Page.Auxiliary, Page.Summary)) {
        val lessonLook = when (app.page) {
            Page.Rating -> if (app.meaningPlan?.plan?.mode == JourneyActivity.Recognition.name) "v-neck" else null
            Page.Auxiliary -> {
                val exercise = app.auxiliary?.exercise
                val prompt = listOf("before", "after", "prompt").joinToString(" ") { exercise?.optString(it).orEmpty() }
                if (waterfrontPrompt.containsMatchIn(prompt)) "beach" else "crop"
            }
            else -> null
        }
        androidx.compose.runtime.CompositionLocalProvider(
            LocalRachelDay provides (app.rachelLessonDay ?: localDay(app.now)),
            LocalRachelLook provides lessonLook,
        ) {
        val library = app.library
        Scaffold(
            modifier = when (app.page) {
                Page.Study, Page.Rating, Page.Auxiliary, Page.Summary ->
                    Modifier.background(Color(0xFF102333))
                else -> Modifier.appLight()
            },
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            snackbarHost = { SnackbarHost(app.snackbar) },
        ) { insets ->
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val reduced = library?.settings?.reducedMotion == true || !android.animation.ValueAnimator.areAnimatorsEnabled() ||
                androidx.compose.ui.platform.LocalContext.current.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode
            val drawer = remember(app.page, reduced) { DrawerMotion(scope, reduced) }
            val navigationAllowed = app.page in setOf(Page.Today, Page.Courses, Page.Library,
                Page.Progress, Page.Settings, Page.Extra)
            val gestures = navigationAllowed && !app.busy && WindowInsets.ime.getBottom(LocalDensity.current) == 0
            val visible by remember(drawer) { androidx.compose.runtime.derivedStateOf { drawer.fraction > 0f || drawer.opened } }
            val covered = if (drawer.opened && !drawer.moving) with(LocalDensity.current) {
                (LocalConfiguration.current.screenWidthDp.dp * .2f + 28.dp).toPx()
            } else Float.POSITIVE_INFINITY
            Box(Modifier.fillMaxSize().padding(insets).imePadding().drawerGesture(gestures, drawer)) {
                androidx.compose.runtime.CompositionLocalProvider(LocalCoveredFrom provides covered, LocalDrawerMotion provides drawer) {
                Box(if (visible) Modifier.clearAndSetSemantics {} else Modifier) {
                DashboardContent(app.page, library?.settings?.reducedMotion == true) { page ->
                    when (page) {
                        Page.Today -> JourneyHome(app, importPack) { drawer.settle(true) }
                        Page.Courses -> CoursePicker(app)
                        Page.Library -> LibraryScreen(app, library, importPack)
                        Page.Progress -> PaddedPage {
                            LaunchedEffect(library, app.course, localDay(app.now)) {
                                if (library != null) app.refreshRecallPath(app.course, app.now)
                            }
                            ProgressContent(library, app.now, app.course, app.recallPath)
                        }
                        Page.Settings -> Preferences(app, library, importPack, importBackup, export)
                        Page.Extra -> ExtraRecallScreen(app)
                        Page.Rating -> androidx.compose.runtime.key(app.meaningPlan?.plan?.id) {
                            MeaningRatingScreen(app)
                        }
                        Page.Study -> androidx.compose.runtime.key(app.card?.eventId) { Study(app) }
                        Page.Summary -> Summary(app)
                        Page.Auxiliary -> AuxiliaryScreen(app)
                    }
                }
                }
                }
                if (visible) JourneyDrawer(app, importPack, drawer)
            }
        }
        app.pendingImport?.let { preview ->
            androidx.compose.runtime.key(preview) { DeckImportDialog(app, preview, library?.decks.orEmpty()) }
        }
        app.pendingRestore?.let { preview ->
            AlertDialog(
                onDismissRequest = { if (!app.busy) app.pendingRestore = null },
                title = { Text(if (app.isJourneyDemo) "Replace demo library?" else "Replace personal library?") },
                text = { Text("This verified backup contains ${preview.events.size} reviews. Restoring replaces the current content, review history and settings on this device.") },
                confirmButton = { TextButton(onClick = { app.restore(preview) }, enabled = !app.busy) { Text("Replace and restore") } },
                dismissButton = { TextButton(onClick = { app.pendingRestore = null }, enabled = !app.busy) { Text("Keep current data") } },
            )
        }
        }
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
    Card(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, edge.copy(alpha = .24f)),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)) {
        Column(Modifier.fillMaxWidth().appLight(1).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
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
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("स्मृत्र", Modifier.weight(1f).semantics { heading() }, fontFamily = WordmarkFont,
            fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineLarge,
            color = Color(0xFFDDD2FF))
        androidx.compose.material3.IconButton(onClick = { app.navigate(Page.Settings) }, enabled = !app.busy) {
            Icon(painterResource(R.drawable.ic_settings), "Settings")
        }
        androidx.compose.material3.IconButton(onClick = importPack, enabled = !app.busy) {
            Icon(painterResource(R.drawable.ic_add), "Import a pack")
        }
    }
    if (library == null) {
        Secondary(if (app.libraryFailed) "The library couldn't open." else "Opening your library…")
        if (app.libraryFailed) Alternative("Retry", !app.busy) { app.run { app.openLibrary() } }
    } else if (library.items.isEmpty()) {
        Panel {
            Text("Start your vocabulary library", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Secondary("Import a vocabulary pack or try the included sample.")
            Action("Import a pack", !app.busy, importPack)
            Alternative("Open sample pack", !app.busy) { app.loadDemo() }
            Alternative("Open learning sample", !app.busy) { app.loadDemo(learning = true) }
        }
    } else {
        val day = localDay(app.now)
        val done = library.done(day)
        val fraction = (done.toFloat() / library.settings.dailyGoal).coerceAtMost(1f)
        Panel {
            Text("Today · $done of ${library.settings.dailyGoal} practiced", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold)
            val progress = if (library.settings.reducedMotion) fraction else animateFloatAsState(fraction, label = "Daily goal").value
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Daily goal progress" })
            Text("${library.streak(day)}-day streak", color = IdentityAmber, style = MaterialTheme.typography.bodyLarge)
        }
        library.decks.forEachIndexed { index, deck ->
            val plan = library.training(app.now, day, deck.id)
            val deckItems = library.inDeck(deck.id)
            DeckSurface(index) {
                Text(deck.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val languages = library.inDeck(deck.id).map(Item::language).distinct().joinToString(" / ") {
                    java.util.Locale.forLanguageTag(it).getDisplayLanguage(java.util.Locale.ENGLISH).ifBlank { it }
                }
                if (languages.isNotBlank() && !languages.equals(deck.name, ignoreCase = true)) {
                    Text(languages, style = MaterialTheme.typography.labelLarge)
                }
                val retry = if (plan.unscheduled.isEmpty()) "" else " · ${plan.unscheduled.size} to retry"
                Text("${plan.due.size} due · ${plan.fresh.size} new$retry", style = MaterialTheme.typography.bodyMedium)
                when {
                    plan.primary.isNotEmpty() -> Action(when {
                        plan.due.isNotEmpty() -> "Review due items"
                        plan.unscheduled.isNotEmpty() -> "Continue study"
                        else -> "Study new items"
                    }, !app.busy) {
                        app.start(plan.primary, Page.Today)
                    }
                    deckItems.isEmpty() -> Secondary("This deck is empty.")
                    else -> {
                        Secondary(if (plan.fresh.isNotEmpty() || plan.unscheduled.isNotEmpty()) "Daily goal complete"
                            else "You're caught up. Reviews appear here when ready.")
                        Alternative("Extra practice", !app.busy) {
                            app.start(plan.fresh.ifEmpty { deckItems }.take(5), rehearsal = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryWordRow(row: LibraryRow, openDetails: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { openDetails(row.id) }
        .drawBehind {
            val thickness = 1.dp.toPx()
            val y = size.height - thickness / 2
            drawLine(colors.surfaceVariant, Offset(0f, y), Offset(size.width, y), thickness)
        }
        .heightIn(min = 57.dp).padding(top = 10.dp, bottom = 11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(row.word.displayWord(), style = typography.titleMedium.copy(
            color = colors.onSurface, fontWeight = FontWeight.Bold))
        BasicText(row.definition, style = typography.bodyMedium.copy(color = colors.onSurface),
            maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        BasicText(row.summary, style = typography.labelMedium.copy(color = colors.onSurfaceVariant))
    }
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun LibraryScreen(app: AppController, library: Library?, importPack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var focusSearch by remember { mutableStateOf(false) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val closeSearch: () -> Unit = { searching = false; focusSearch = false; query = ""; keyboard?.hide() }
    androidx.activity.compose.BackHandler(searching, onBack = closeSearch)
    var details by rememberSaveable { mutableStateOf<String?>(null) }
    var deck by rememberSaveable { mutableStateOf<String?>(null) }
    var state by rememberSaveable { mutableStateOf("All") }
    var stateMenu by remember { mutableStateOf(false) }
    var deckMenu by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var querySettled by remember { mutableStateOf(query) }
    androidx.compose.runtime.LaunchedEffect(query) {
        kotlinx.coroutines.delay(150)
        querySettled = query.trim()
    }
    val decks = library?.decks.orEmpty()
    val deckNames = remember(decks) { decks.associate { it.id to it.name } }
    val index = library?.searchIndex
    var search by remember(index) {
        mutableStateOf(index?.takeIf { it.isInitialized() }?.value)
    }
    androidx.compose.runtime.LaunchedEffect(index) {
        if (index != null && search == null) {
            search = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { index.value }
        }
    }
    val words = search?.words.orEmpty()
    val memories = library?.memories.orEmpty()
    val reviewed = library?.reviewedItems.orEmpty()
    val dueTimes = remember(memories) { memories.values.map(Memory::due).sorted() }
    val dueThreshold by remember(dueTimes, app) {
        androidx.compose.runtime.derivedStateOf { libraryDueThreshold(dueTimes, app.now) }
    }
    fun status(item: Item) = itemStatus(item, memories, dueThreshold, reviewed)
    val items = remember(search, deck, querySettled, state, memories, reviewed, dueThreshold) {
        search?.matching(querySettled, deck, state, memories, dueThreshold, reviewed).orEmpty()
    }
    val groups = remember(items, library?.deckByItem, deckNames, memories, reviewed, dueThreshold) {
        items.groupBy { senses -> library?.deckByItem?.get(senses.first().id) to senses.first().language }
            .entries.sortedWith(compareBy({ deckNames[it.key.first].orEmpty() }, { it.key.second }))
            .map { (group, rows) -> group to rows.map { libraryRow(it, ::status) } }
    }
    val openDetails: (String) -> Unit = remember { { details = it } }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            Spacer(Modifier.heightIn(min = 12.dp))
            Row(Modifier.fillMaxWidth().glassSurface().padding(start = 16.dp, end = 6.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Heading("Library") }
                androidx.compose.material3.IconButton(onClick = {
                    if (searching) closeSearch() else { searching = true; focusSearch = true }
                }) { Icon(painterResource(if (searching) R.drawable.ic_close else R.drawable.ic_search),
                    if (searching) "Close search" else "Search") }
            }
        }
        item {
            val searchInput: @Composable () -> Unit = {
                androidx.compose.runtime.LaunchedEffect(focusSearch) {
                    if (focusSearch) {
                        kotlinx.coroutines.delay(150)
                        focus.requestFocus()
                        keyboard?.show()
                        focusSearch = false
                    }
                }
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus),
                    label = { Text("Search words, meanings, tags or POS") }, singleLine = true)
            }
            if (library?.settings?.reducedMotion == true) {
                if (searching) searchInput()
            } else androidx.compose.animation.AnimatedVisibility(searching) { searchInput() }
        }
        item {
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (decks.isNotEmpty()) Box {
                OutlinedButton(onClick = { deckMenu = true }, modifier = Modifier.glassSurface(), border = null) { Text(deckNames[deck] ?: "All decks") }
                DropdownMenu(expanded = deckMenu, onDismissRequest = { deckMenu = false }) {
                    DropdownMenuItem(text = { Text("All decks") }, onClick = { deck = null; deckMenu = false })
                    decks.forEach { option ->
                        DropdownMenuItem(text = { Text(option.name) }, onClick = { deck = option.id; deckMenu = false })
                    }
                    if (deck != null) DropdownMenuItem(text = { Text("Rename this deck") },
                        onClick = { deckMenu = false; renaming = true })
                }
            }
            Box {
                OutlinedButton(onClick = { stateMenu = true }, modifier = Modifier.glassSurface(), border = null) { Text("Status · $state") }
                DropdownMenu(expanded = stateMenu, onDismissRequest = { stateMenu = false }) {
                    listOf("All", "New", "Due", "To retry", "Scheduled").forEach { option ->
                        DropdownMenuItem(text = { Text(option) }, onClick = { state = option; stateMenu = false })
                    }
                }
            }
            }
        }
        if (items.isEmpty()) item {
            Secondary(when {
                library != null && search == null -> "Opening your library…"
                decks.isEmpty() -> "Your library is empty."
                else -> "No matching items."
            })
            if (decks.isEmpty()) Alternative("Import a pack", !app.busy, importPack)
        }
        groups.forEach { (group, rows) ->
            val language = java.util.Locale.forLanguageTag(group.second).getDisplayLanguage(java.util.Locale.ENGLISH)
            item(key = group) {
                Text(listOfNotNull(deckNames[group.first], language).distinct().joinToString(" · "),
                    Modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
            items(rows, key = LibraryRow::id, contentType = { "word" }) { row ->
                LibraryWordRow(row, openDetails)
            }
        }
        item { Spacer(Modifier.heightIn(min = 12.dp)) }
    }
    if (renaming) deck?.let { deckId ->
        var name by rememberSaveable(deckId) { mutableStateOf(deckNames[deckId].orEmpty()) }
        AlertDialog(onDismissRequest = { renaming = false }, title = { Text("Rename deck") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Deck name") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { app.renameDeck(deckId, name); renaming = false },
                    enabled = name.isNotBlank() && !app.busy) { Text("Save") }
            })
    }
    details?.let(words::get)?.let { senses ->
        AlertDialog(onDismissRequest = { details = null }, title = { Text(senses.first().form.displayWord()) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                senses.forEach { sense ->
                    Text(sense.meaning, style = MaterialTheme.typography.titleMedium)
                    Secondary(listOf(sense.language, sense.partOfSpeech).filter { it.isNotBlank() }.joinToString(" · "))
                    Secondary(status(sense))
                    if (decks.size > 1) {
                        var moving by remember(sense.id) { mutableStateOf(false) }
                        Box {
                            TextButton(onClick = { moving = true }) { Text("Move to deck") }
                            DropdownMenu(moving, { moving = false }) {
                                decks.filter { it.id != library?.deckByItem?.get(sense.id) }.forEach { target ->
                                    DropdownMenuItem(text = { Text(target.name) }, onClick = {
                                        moving = false
                                        details = null
                                        app.moveItem(sense.id, target.id)
                                    })
                                }
                            }
                        }
                    }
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

private enum class PreferencesSection(val title: String, val description: String, val icon: Int) {
    Study("Study", "Daily practice goal", R.drawable.ic_book),
    Appearance("Appearance & accessibility", "Motion preferences", R.drawable.ic_settings),
    Feedback("Sound & vibration", "Sound effects, volume and haptics", R.drawable.ic_progress),
    Data("Data & import/export", "Vocabulary packs and offline backups", R.drawable.ic_add),
    About("About", "App version and open-source credits", R.drawable.ic_today),
}

@Composable
private fun Preferences(app: AppController, library: Library?, importPack: () -> Unit,
    importBackup: () -> Unit, export: () -> Unit) = PaddedPage {
    var section by rememberSaveable { mutableStateOf<PreferencesSection?>(null) }
    androidx.activity.compose.BackHandler(section != null && !app.busy) { section = null }
    TextButton(onClick = { if (section == null) app.navigate(Page.Today) else section = null },
        enabled = !app.busy, modifier = Modifier.heightIn(min = 48.dp)) { Text("‹ Back") }
    Heading(section?.title ?: "Settings")
    val settings = library?.settings ?: return@PaddedPage
    when (section) {
        null -> PreferencesSection.entries.forEach { option ->
            Row(Modifier.fillMaxWidth().glassSurface().heightIn(min = 80.dp).clickable(enabled = !app.busy,
                role = Role.Button, onClick = { section = option }).padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(painterResource(option.icon), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(option.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(option.description, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("›", style = MaterialTheme.typography.headlineSmall)
            }
        }
        PreferencesSection.Study -> Panel {
            Text("Course workload", style = MaterialTheme.typography.titleLarge)
            Secondary("Courses start with your previous daily goal. Each setting caps new daily plans; a plan may be smaller when fewer questions are ready.")
            journeyCourses.forEach { course ->
                val limit = settings.workload(course)
                Text("${course.label} · Up to $limit questions per activity")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { app.preferences(settings.withWorkload(course, limit - 1)) },
                        enabled = !app.busy && limit > 1, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("Fewer")
                    }
                    OutlinedButton(onClick = { app.preferences(settings.withWorkload(course, limit + 1)) },
                        enabled = !app.busy && limit < 30, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("More")
                    }
                }
            }
            PreferenceSwitch("Start recall without clues", app.startWithoutClues, !app.busy, app::updateCluePreference)
            Secondary("Turn this on to enter full answers before seeing any clues.")
        }
        PreferencesSection.Appearance -> Panel {
            PreferenceSwitch("Reduce motion", settings.reducedMotion, !app.busy) {
                app.preferences(settings.copy(reducedMotion = it))
            }
        }
        PreferencesSection.Feedback -> Panel {
            PreferenceSwitch("Haptic feedback", settings.haptics, !app.busy) { app.preferences(settings.copy(haptics = it)) }
            if (app.isJourneyDemo) {
                PreferenceSwitch("English speech · Ava", app.speechEnabled, !app.busy) { app.speech(it) }
                Secondary("Demo audio · ${app.voice.clips.size} clips. Reimport the audio pack separately after moving a backup.")
                if (app.speechEnabled) androidx.compose.material3.Slider(value = app.speechVolume,
                    onValueChange = { app.speech(true, it) },
                    modifier = Modifier.semantics { contentDescription = "Speech volume" }, steps = 9)
            }
            PreferenceSwitch("Sound effects", app.soundEnabled, !app.busy) { app.setSound(it) }
            if (app.soundEnabled) {
                Text("Sound volume · ${(app.soundVolume * 100).toInt()}%")
                androidx.compose.material3.Slider(value = app.soundVolume, onValueChange = app::updateSoundVolume,
                    modifier = Modifier.semantics { contentDescription = "Sound volume" }, steps = 9)
            }
            if (app.soundEnabled || settings.haptics) {
                Alternative("Preview success feedback") { app.feedback.send(null, FeedbackEvent.Preview) }
            }
        }
        PreferencesSection.Data -> {
            Secondary("Author a vocabulary pack with the Smrutra CLI, then import the .smrpack file here.")
            Alternative("Import a pack", !app.busy, importPack)
            Alternative("Open learning sample", !app.busy) { app.loadDemo(learning = true) }
            Alternative("Export backup", !app.busy && library.items.isNotEmpty(), export)
            Alternative("Restore backup", !app.busy, importBackup)
        }
        PreferencesSection.About -> {
            val context = androidx.compose.ui.platform.LocalContext.current
            val version = remember(context) {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }
            Text("स्मृत्र · ${version.orEmpty()}", style = MaterialTheme.typography.titleLarge)
            Secondary("Offline vocabulary practice. Scheduling uses fsrs-rs (BSD-3-Clause). The interface uses AndroidX Compose and Room (Apache-2.0).")
            var license by rememberSaveable { mutableStateOf(0) }
            Alternative("Atkinson Hyperlegible Next license") { license = R.raw.atkinson_ofl }
            Alternative("Inter font license") { license = R.raw.inter_ofl }
            Alternative("Rajdhani font license") { license = R.raw.rajdhani_ofl }
            Alternative("Bricolage Grotesque font license") { license = R.raw.bricolage_ofl }
            if (license != 0) {
                val notice = remember(license) { context.resources.openRawResource(license).bufferedReader().use { it.readText() } }
                AlertDialog(onDismissRequest = { license = 0 }, title = { Text("SIL Open Font License") },
                    text = { Text(notice, Modifier.verticalScroll(rememberScrollState())) },
                    confirmButton = { TextButton(onClick = { license = 0 }) { Text("Close") } })
            }
        }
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
private fun Study(app: AppController) {
    val card = app.card ?: return
    androidx.compose.runtime.LaunchedEffect(card.eventId) { app.prepareLetterClue(card) }
    val mask = card.letterMask?.takeUnless { card.fullAnswer }
    val keyboard = LocalSoftwareKeyboardController.current
    val completed = app.sessionSize - app.queue.size + if (card.saved && !app.submitting && !app.voice.waiting) 1 else 0
    val reduced = app.library?.settings?.reducedMotion == true
    val answer = if (mask == null) card.answer else card.missingLetters
    val valid = if (mask == null) answer.isNotBlank() else completeLetterClue(mask, answer) != null
    val submit = { keyboard?.hide(); app.checkAnswer() }
    val ready = card.letterClueReady || card.rehearsal || card.fullAnswer
    val pendingVoice = app.voice.waiting || app.submitting
    val speechQuestion = SpokenQuestion("demo/${app.sessionId}/${card.eventId}", card.item,
        if (card.feedback == null) SpokenPhase.Clue else SpokenPhase.Answer)
    ReportSpeech(app, speechQuestion)
    val feedback = card.feedback.takeUnless { pendingVoice }
    val unlocked = !app.busy && !app.voice.locked
    androidx.compose.runtime.LaunchedEffect(feedback, unlocked) {
        if (feedback != null) app.traceVoice("recall visible enabled=$unlocked")
    }
    val correct = feedback?.optBoolean("correct") == true && !card.revealed
    val reaction = when {
        feedback == null && card.hintLevel > 0 -> Expressions.resolve("hint")
        feedback == null && valid -> Expressions.authored("gesture.hands_clasped")
        feedback == null && card.rehearsal -> Expressions.resolve("greeting")
        feedback == null -> Expressions.resolve("neutral")
        card.revealed -> Expressions.authored("face.surprised")
        !correct && card.rehearsal -> Expressions.authored("face.disappointed")
        !correct -> Expressions.forFeedback(FeedbackEvent.Missed)
        card.hintLevel > 0 || card.rehearsal -> Expressions.forFeedback(FeedbackEvent.Assisted)
        else -> Expressions.forFeedback(FeedbackEvent.Correct)
    }
    val resultTitle = when {
        card.revealed -> "Answer revealed"
        !correct -> "Not quite"
        card.rehearsal -> "Practice complete"
        card.hintLevel > 0 -> "Correct with a clue"
        else -> "Correct"
    }
    val continuation = when {
        feedback == null -> null
        card.saved -> if (app.queue.size == 1) "Finish session" else "Next item"
        !correct || card.hintLevel > 0 || card.rehearsal -> "Save and continue"
        else -> null
    }
    LessonShell(completed, app.sessionSize, reduced, !app.busy, "Close lesson", app::leaveStudy, questionKey = card.eventId,
        footer = when {
            pendingVoice -> null
            feedback == null && ready -> ({
                GameButton("Check answer", submit, Modifier.fillMaxWidth(), valid && !app.busy, reduced)
            })
            feedback != null && continuation != null -> ({
                LessonResponseDock(correct, reduced, resultTitle, "Answer · " + feedback.getString("answer").displayWord(),
                    unlocked, onContinue = {
                        if (card.saved) app.advance() else app.rate(if (correct) "good" else "again")
                    }, action = continuation)
            })
            else -> null
        }) {
        QuestionTitle(if (card.rehearsal) "Practice the word" else if (mask != null) "Fill the letters" else "Recall the word", card.eventId, reduced)
        val density = LocalDensity.current
        val roomForPortrait = density.fontScale <= 1.25f &&
            WindowInsets.ime.getBottom(density) == 0
        val prompt: @Composable (Boolean?) -> Unit = { above ->
            val body: @Composable () -> Unit = {
                if (card.item.partOfSpeech.isNotBlank()) Secondary(card.item.partOfSpeech)
                Text(card.item.meaning, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (mask != null && card.feedback == null) {
                    val preview = letterPreview(mask, card.missingLetters)
                    Text(preview, style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { contentDescription = preview.replace(LETTER_SLOT.toString(), " blank ") })
                } else if (card.hintText.isNotEmpty()) {
                    Text("Clue · " + card.hintText.replace("＿", "＿\u2009"), style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
            if (above == null) Panel { body() }
            else PromptBubble(above) { Column(Modifier.fillMaxWidth()) { body() } }
        }
        if (roomForPortrait) {
            val measurer = rememberTextMeasurer()
            val style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val portrait = (maxWidth.value * .45f).toInt().coerceIn(104, 170)
                val remaining = with(density) { (maxWidth - portrait.dp - 38.dp).roundToPx() }.coerceAtLeast(1)
                val measured = measurer.measure(card.item.meaning, style,
                    maxLines = 3, constraints = Constraints(maxWidth = remaining))
                if (measured.hasVisualOverflow) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        RachelSpeech(app, speechQuestion, reduced) {
                            CastPortrait(guides.first(), reaction, reduced, portrait)
                        }
                        prompt(true)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RachelSpeech(app, speechQuestion, reduced) {
                            CastPortrait(guides.first(), reaction, reduced, portrait)
                        }
                        Box(Modifier.weight(1f)) { prompt(false) }
                    }
                }
            }
        } else {
            if (app.voice.legal(speechQuestion)) RachelSpeech(app, speechQuestion, reduced) {
                CastPortrait(guides.first(), reaction, reduced, 64)
            }
            prompt(null)
        }
        if (pendingVoice) return@LessonShell
        val example = app.voice.clip(card.item, "example")?.text
        if (feedback != null && example != null) Text(example)
        if (feedback == null) {
            if (!ready) return@LessonShell
            OutlinedTextField(answer, { input ->
                if (mask == null && input.length <= 512) app.card = card.copy(answer = input)
                if (mask != null && input.length <= mask.count { it == LETTER_SLOT } && input.all { it in '!'..'~' }) {
                    app.card = card.copy(missingLetters = input)
                }
            },
                Modifier.fillMaxWidth(), label = { Text(if (mask == null) "Full answer" else "Missing letters") },
                supportingText = if (mask != null) ({ Text("Type the blanks from left to right.") }) else null,
                singleLine = true, enabled = !app.busy,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onDone = { if (valid && !app.busy) submit() }))
            if (mask != null) {
                if (card.nextLetterMask != null) Alternative("Show one more letter", !app.busy) { app.revealExtraLetter() }
                Alternative("Type full answer", !app.busy) { app.useFullAnswer() }
            }
            else if (card.hintLevel < 2) Alternative(if (card.hintLevel == 0) "Show word length" else "Show letter clues", !app.busy) { app.hint() }
            Alternative("Reveal answer", !app.busy) { keyboard?.hide(); app.checkAnswer(true) }
        } else {
            val examples = feedback.getJSONArray("examples")
            if (continuation == null || !feedback.isNull("usage") ||
                feedback.optBoolean("known_contrast") || examples.length() > 0) {
                val tone = if (correct) IdentitySuccess else MaterialTheme.colorScheme.error
                Panel(tone) {
                    if (continuation == null) {
                        Text(resultTitle, style = MaterialTheme.typography.titleLarge, color = tone,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        Text("Answer · " + feedback.getString("answer").displayWord(), style = MaterialTheme.typography.headlineMedium)
                    }
                    if (!feedback.isNull("usage")) Secondary(feedback.getString("usage"))
                    if (feedback.optBoolean("known_contrast")) Secondary("That is a related word. This sense asks for the target shown above.")
                    repeat(examples.length()) { if (examples.getString(it) != example) Secondary("Example · " + examples.getString(it)) }
                }
            }
            if (card.saved && !card.rehearsal && (!correct || card.hintLevel > 0)) {
                Alternative("Practice once more", unlocked) { app.retryUnaided() }
            }
            if (continuation == null) {
                Secondary("How easily did you recall it?")
                listOf(listOf("Again", "Hard"), listOf("Good", "Easy")).forEach { ratings ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ratings.forEach { rating ->
                            GameButton(rating, { app.rate(rating.lowercase(java.util.Locale.ROOT)) },
                                Modifier.weight(1f), enabled = unlocked, reducedMotion = reduced)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Summary(app: AppController) {
    if (app.finishedSession) {
        val result = app.results
        LessonFinish("session:${app.sessionId}", "Session complete!",
            if (app.sessionRehearsal) "${result.total} practice attempts" else "${result.total} reviews",
            listOf(ResultStat("Unaided", result.correct), ResultStat("Assisted", result.assisted),
                ResultStat("Missed or Again", result.missed)),
            app.library?.settings?.reducedMotion == true, !app.busy,
            if (app.summaryReturnsToExtra) "Back to extra work" else "Back to Home", app::leaveSummary)
        return
    }
    PaddedPage {
    Heading("Session summary")
    Panel {
        val total = app.results.total
        val noun = when {
            app.sessionRehearsal && total == 1 -> "practice attempt"
            app.sessionRehearsal -> "practice attempts"
            total == 1 -> "review"
            else -> "reviews"
        }
        Text("$total $noun", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Secondary("${app.results.correct} correct without clues")
        Secondary("${app.results.assisted} correct with support")
        Secondary("${app.results.missed} missed or rated Again")
    }
    Action(if (app.summaryReturnsToExtra) "Back to extra work" else "Back to Home") { app.leaveSummary() }
    }
}
