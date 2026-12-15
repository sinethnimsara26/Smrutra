package com.smrutra.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val JourneyGlyphBackground = Color(0xFF211932)
internal val JourneyGlyphForeground = Color(0xFFF8F0FF)
internal val JourneyCaption = Color(0xFFE2CBFF)
internal val JourneyPopupBackground = Color(0xFF362A55)

@Composable
internal fun JourneyHome(app: AppController, importPack: () -> Unit) {
    val courses = rememberSaveableStateHolder()
    courses.SaveableStateProvider(app.course.id) { CoursePath(app, importPack) }
}

@Composable
private fun CoursePath(app: AppController, importPack: () -> Unit) {
    var menu by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var highlightedId by remember { mutableStateOf<String?>(null) }
    var highlightRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(highlightRequest) {
        if (highlightRequest != 0) {
            delay(900)
            highlightedId = null
        }
    }
    val today = localDay(app.now)
    val plans = app.recallPath
    val snapshot = app.library
    val candidates = remember(snapshot, app.course) { snapshot?.recallCandidates(app.course).orEmpty() }
    val readyCount by remember(candidates, app) {
        derivedStateOf { candidates.count { it.availableAt <= app.now } }
    }
    val currentRecallExists = plans.any { it.plan.day == today && it.plan.mode == JourneyActivity.Recall.name }
    val planAvailability = if (currentRecallExists) 0 else readyCount
    val target = plans.indexOfFirst { it.plan.day == today && it.resolved < it.plan.plannedTotal }
        .takeIf { it >= 0 } ?: plans.indexOfLast { it.plan.day <= today }.coerceAtLeast(0)
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val reduced = app.library?.settings?.reducedMotion == true
    var initializedDay by rememberSaveable(app.course.id) { mutableStateOf<Long?>(null) }
    val visibleDay by remember(plans, list, today) {
        derivedStateOf {
            val layout = list.layoutInfo
            val anchor = layout.viewportStartOffset + (layout.viewportEndOffset - layout.viewportStartOffset) * 2 / 3
            val nearest = layout.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset + it.size / 2 - anchor) }
            plans.getOrNull(nearest?.index ?: list.firstVisibleItemIndex)?.plan?.day ?: today
        }
    }
    LaunchedEffect(app.course, snapshot, today, planAvailability) {
        if (snapshot != null) app.refreshRecallPath(app.course, app.now)
    }
    LaunchedEffect(plans, today) {
        if (initializedDay != today && plans.any { it.plan.day == today }) {
            list.scrollToItem(target)
            initializedDay = today
        } else if (initializedDay == null && plans.isNotEmpty()) {
            list.scrollToItem(target)
            initializedDay = today
        }
    }
    BackHandler(menu) { menu = false }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("स्मृत्र", Modifier.weight(1f), fontFamily = WordmarkFont,
                style = MaterialTheme.typography.headlineMedium)
            FilledTonalButton(onClick = { app.navigate(Page.Courses) }, modifier = Modifier.weight(1f, fill = false)) {
                Text(app.course.label)
            }
            TextButton(onClick = { menu = true }, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
                Text("Menu")
            }
        }
        Text(LocalDate.ofEpochDay(visibleDay).format(DateTimeFormatter.ofPattern("MMM d, uuuu")),
            Modifier.align(Alignment.CenterHorizontally).padding(6.dp), color = JourneyCaption)
        if (plans.isEmpty()) {
            Text(if (app.library == null) "Opening your course…" else "No recall activity available today",
                Modifier.padding(24.dp))
        } else {
            BoxWithConstraints(Modifier.weight(1f)) {
                val fontScale = LocalDensity.current.fontScale
                val portraitSize = (maxWidth.value * if (fontScale >= 1.5f) .28f else .42f)
                    .coerceIn(84f, 174f).toInt()
                val portraitCenter = maxHeight * (2f / 3f)
                LazyColumn(state = list, modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 18.dp, end = portraitSize.dp + 12.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    itemsIndexed(plans, key = { _, node -> node.plan.id }) { index, node ->
                        Column(Modifier.fillMaxWidth()) {
                            val previousDay = plans.getOrNull(index - 1)?.plan?.day
                            val gap = previousDay?.let { node.plan.day - it - 1 } ?: 0
                            if (gap > 0) UnrecordedDays(gap)
                            Box(Modifier.fillMaxWidth(), contentAlignment =
                                if (index % 2 == 0) Alignment.CenterStart else Alignment.CenterEnd) {
                                RecallNode(node, selectedId == node.plan.id,
                                    open = { selectedId = node.plan.id }, dismiss = { selectedId = null },
                                    start = { app.startJourney(node) },
                                    review = { app.replayJourney(node) },
                                    extra = { app.openExtra(node) },
                                    dateAvailable = node.plan.day <= today,
                                    highlighted = highlightedId == node.plan.id,
                                    reducedMotion = reduced)
                            }
                        }
                    }
                    val gap = today - plans.last().plan.day - 1
                    if (gap > 0) item(key = "gap-before-today") { UnrecordedDays(gap) }
                }
                val current = plans.getOrNull(target)
                val pose = when {
                    current?.let { it.resolved == it.plan.plannedTotal } == true -> "celebrate"
                    current?.let { it.resolved > 0 } == true -> "assisted"
                    else -> "relationship.teasing"
                }
                Box(Modifier.align(Alignment.TopEnd)
                    .offset(y = (portraitCenter - portraitSize.dp / 2f).coerceAtLeast(0.dp))
                    .size(portraitSize.dp)
                    .clickable(onClickLabel = "Return to today", role = Role.Button) {
                        selectedId = null
                        scope.launch {
                            if (reduced) list.scrollToItem(target) else list.animateScrollToItem(target)
                            highlightedId = plans.getOrNull(target)?.plan?.id
                            highlightRequest++
                        }
                    }) {
                    CastPortrait(guides.first(), Expressions.authored(pose), reduced, portraitSize)
                }
            }
        }
    }
    if (menu) Dialog(onDismissRequest = { menu = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.matchParentSize().clickable(onClickLabel = "Dismiss menu") { menu = false })
            Surface(Modifier.fillMaxHeight().fillMaxWidth(.8f), color = Color(0xFF26203D),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { menu = false }) { Text("Close menu") }
                    listOf("Home" to Page.Today, "Progress" to Page.Progress,
                        "Library" to Page.Library, "Settings" to Page.Settings).forEach { (label, page) ->
                        TextButton(onClick = { menu = false; app.navigate(page) }) { Text(label) }
                    }
                    TextButton(onClick = { menu = false; importPack() }) { Text("Import a pack") }
                }
            }
        }
    }
}

@Composable
private fun UnrecordedDays(days: Long) {
    Text(if (days == 1L) "1 day without a recorded plan" else "$days days without recorded plans",
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        style = MaterialTheme.typography.labelMedium, color = JourneyCaption,
        textAlign = TextAlign.Center)
}

@Composable
private fun RecallNode(node: PlannedJourney, expanded: Boolean, open: () -> Unit, dismiss: () -> Unit,
    start: () -> Unit, review: (() -> Unit)? = null, extra: (() -> Unit)? = null,
    dateAvailable: Boolean = true, highlighted: Boolean = false, reducedMotion: Boolean = false) {
    val total = node.plan.plannedTotal
    val resolved = node.resolved
    val finished = resolved == total
    val rating = node.plan.mode == JourneyActivity.MeaningRating.name
    val recognition = node.plan.mode == JourneyActivity.Recognition.name
    val contextual = node.plan.mode == JourneyActivity.Context.name
    val title = when {
        contextual -> "Practice in context"
        rating -> "Rate meaning"
        recognition -> "Recognize meaning"
        else -> "Recall"
    }
    Box {
        val face = when {
            finished -> Color(0xFF296B66)
            contextual -> Color(0xFF37684B)
            rating -> Color(0xFF75433A)
            recognition -> Color(0xFF385683)
            else -> Color(0xFF574180)
        }
        val glow = when {
            finished -> Color(0xFF96FFE0)
            rating -> Color(0xFFFFD2AB)
            recognition -> Color(0xFFBFE7FF)
            else -> Color(0xFFE6CEFF)
        }
        val halo = animateFloatAsState(if (highlighted) 1f else 0f,
            tween(if (reducedMotion) 0 else 220), label = "Highlighted activity")
        Column(Modifier.widthIn(min = 94.dp, max = 148.dp)
            .clickable(role = Role.Button, onClick = open)
            .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(width = 82.dp, height = 88.dp).drawBehind {
                val alpha = halo.value
                if (alpha > 0f) drawCircle(glow, radius = 42.dp.toPx(), alpha = alpha,
                    style = Stroke(width = 2.dp.toPx()))
            }, contentAlignment = Alignment.TopCenter) {
                Box(Modifier.align(Alignment.BottomCenter).size(78.dp).shadow(8.dp, CircleShape)
                    .background(Color(0xFF120E20), CircleShape))
                Box(Modifier.size(78.dp)
                    .background(Brush.verticalGradient(listOf(glow.copy(alpha = .65f), face, face)),
                        CircleShape)
                    .border(1.dp, glow.copy(alpha = .75f), CircleShape),
                    contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = { resolved.toFloat() / total },
                        modifier = Modifier.size(64.dp), color = glow,
                        trackColor = Color(0xFF1C1830).copy(alpha = .55f), strokeWidth = 4.dp)
                    Box(Modifier.size(46.dp).background(JourneyGlyphBackground, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Text(when {
                            finished -> "✓"
                            contextual -> "✦"
                            rating -> "◆"
                            recognition -> "≋"
                            else -> "↺"
                        }, fontSize = with(LocalDensity.current) { 24.dp.toSp() }, color = JourneyGlyphForeground,
                            modifier = Modifier.clearAndSetSemantics {})
                    }
                }
            }
            Text(title, fontWeight = FontWeight.Bold, color = Color(0xFFF8F0FF),
                textAlign = TextAlign.Center)
            Text("$resolved / $total", color = glow, style = MaterialTheme.typography.labelLarge)
        }
        if (expanded) {
            val margin = with(androidx.compose.ui.platform.LocalDensity.current) { 16.dp.roundToPx() }
            val position = remember(margin) { JourneyPopupPosition(margin) }
            Popup(position, onDismissRequest = dismiss, properties = PopupProperties(focusable = true)) {
                val panel = JourneyPopupBackground
                Box(Modifier.drawBehind {
                    val anchor = position.pointer ?: return@drawBehind
                    val inset = 24.dp.toPx().coerceAtMost(size.width / 2)
                    val x = anchor.x.toFloat().coerceIn(inset, size.width - inset)
                    val base = 10.dp.toPx()
                    val tipY = if (anchor.pointsUp) 0f else size.height
                    val baseY = if (anchor.pointsUp) base + 1f else size.height - base - 1f
                    drawPath(Path().apply {
                        moveTo(x, tipY)
                        lineTo(x - base, baseY)
                        lineTo(x + base, baseY)
                        close()
                    }, panel)
                }.padding(vertical = 10.dp)) {
                    Surface(Modifier.widthIn(max = 260.dp),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                        color = panel, shadowElevation = 8.dp) {
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(title, style = MaterialTheme.typography.titleLarge)
                            Text(when {
                                contextual -> "Use the word in an authored example or dialogue."
                                rating -> "Recall the meaning, then rate how easily it came to mind."
                                recognition -> "Choose the meaning that matches the word."
                                else -> "Recall the word from its meaning."
                            })
                            Text(if (node.plan.activity.startsWith("Extra")) "$resolved of $total resolved"
                                else "$resolved of $total resolved · ${node.completedThatDay} on this day")
                            if (!dateAvailable) Text("This activity is dated after today.")
                            if (node.completedThatDay < resolved && !node.plan.activity.startsWith("Extra")) {
                                Text("${resolved - node.completedThatDay} completed on a later day")
                            }
                            if (finished && (recognition || contextual)) {
                                Text("${node.slots.count { it.recognized == true }} correct")
                            }
                            FilledTonalButton(onClick = if (finished) review ?: dismiss else start,
                                enabled = dateAvailable || finished && review == null,
                                modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(if (finished) { if (review == null) "Close" else "Review" }
                                    else if (resolved == 0) "Start" else "Continue")
                            }
                            if (finished && extra != null) {
                                FilledTonalButton(onClick = extra, enabled = dateAvailable,
                                    modifier = Modifier.heightIn(min = 48.dp)) { Text("Extra work") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExtraRecallScreen(app: AppController) {
    val origin = app.extraOrigin
    var expanded by rememberSaveable(origin?.id) { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val reduced = app.library?.settings?.reducedMotion == true
    val snapshot = app.library
    val day = localDay(app.now)
    LaunchedEffect(origin, snapshot, day) {
        if (origin != null && snapshot != null) app.refreshExtra(origin, app.now)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        TextButton(onClick = { app.navigate(Page.Today) }) { Text("Back") }
        Text(when (origin?.mode) {
            JourneyActivity.Recognition.name -> "Extra recognition"
            JourneyActivity.MeaningRating.name -> "Extra meaning ratings"
            JourneyActivity.Context.name -> "Extra contextual practice"
            else -> "Extra recall"
        }, style = MaterialTheme.typography.headlineLarge)
        val packs = app.extraPath
        val current = packs.indexOfLast { it.resolved < it.plan.plannedTotal }
        if (current < 0) Text("No more questions are ready.", Modifier.padding(vertical = 12.dp))
        BoxWithConstraints(Modifier.weight(1f)) {
            val fontScale = LocalDensity.current.fontScale
            val portraitSize = (maxWidth.value * if (fontScale >= 1.5f) .28f else .42f)
                .coerceIn(84f, 174f).toInt()
            LazyColumn(state = list, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(end = portraitSize.dp + 12.dp, top = 18.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)) {
                itemsIndexed(packs, key = { _, pack -> pack.plan.id }) { index, pack ->
                    Box(Modifier.fillMaxWidth(),
                        contentAlignment = if (index % 2 == 0) Alignment.CenterStart else Alignment.CenterEnd) {
                        RecallNode(pack, expanded == pack.plan.id, open = { expanded = pack.plan.id },
                            dismiss = { expanded = null }, start = { expanded = null; app.startJourney(pack) })
                    }
                }
            }
            Box(Modifier.align(Alignment.TopEnd)
                .offset(y = (maxHeight * (2f / 3f) - portraitSize.dp / 2f).coerceAtLeast(0.dp))
                .size(portraitSize.dp).clickable(enabled = packs.isNotEmpty(),
                onClickLabel = "Return to the latest pack", role = Role.Button) {
                scope.launch {
                    val index = if (current >= 0) current else packs.lastIndex
                    if (reduced) list.scrollToItem(index) else list.animateScrollToItem(index)
                }
            }) { CastPortrait(guides.first(), Expressions.resolve("correct"), reduced, portraitSize) }
        }
    }
}

internal data class JourneyPopupPointer(val x: Int, val pointsUp: Boolean)

internal class JourneyPopupPosition(private val margin: Int) : PopupPositionProvider {
    var pointer by mutableStateOf<JourneyPopupPointer?>(null)
        private set

    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
        layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
        val maxY = (windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin)
        val centered = anchorBounds.center.x - popupContentSize.width / 2
        val below = anchorBounds.bottom + margin
        val above = anchorBounds.top - popupContentSize.height - margin
        val placeBelow = below <= maxY || above < margin && anchorBounds.top < windowSize.height - anchorBounds.bottom
        val x = centered.coerceIn(margin, maxX)
        val y = (if (placeBelow) below else above).coerceIn(margin, maxY)
        pointer = JourneyPopupPointer(anchorBounds.center.x - x, pointsUp = placeBelow)
        return IntOffset(x, y)
    }
}

@Composable
internal fun CoursePicker(app: AppController) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TextButton(onClick = { app.navigate(Page.Today) }) { Text("Back") }
        Text("Courses", style = MaterialTheme.typography.headlineLarge)
        journeyCourses.forEachIndexed { index, course ->
            DeckSurface(index) {
                val count = app.library?.items?.count { course.includes(it.language) } ?: 0
                Text(course.label, style = MaterialTheme.typography.titleLarge)
                Text("$count vocabulary senses")
                FilledTonalButton(onClick = { app.chooseCourse(course) }) {
                    Text(if (course == app.course) "✓ Selected" else "Open course")
                }
            }
        }
    }
}
