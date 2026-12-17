package com.smrutra.app

import androidx.activity.compose.BackHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.LayoutCoordinates
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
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

// Translate the entire interactive node in its layer without relaying out the card.
// The middle of the viewport clears the mascot. Both ends return to the left.
private fun Modifier.aroundRachel(
    list: androidx.compose.foundation.lazy.LazyListState,
    index: Int,
    portrait: Int,
) = layout { measurable, constraints ->
    val child = measurable.measure(constraints.copy(minWidth = 0))
    val width = constraints.maxWidth
    val travel = (width - child.width).coerceAtLeast(0)
    val outer = minOf(travel - 6.dp.roundToPx(), portrait.dp.roundToPx() + 42.dp.roundToPx())
        .coerceAtLeast(0)
    layout(width, child.height) {
        child.placeWithLayer(0, 0) {
            val viewport = list.layoutInfo
            val item = viewport.visibleItemsInfo.firstOrNull { it.index == index }
            val height = (viewport.viewportEndOffset - viewport.viewportStartOffset).coerceAtLeast(1)
            val center = (item?.offset ?: 0) - viewport.viewportStartOffset + child.height / 2f
            val arc = pathArc(center / height)
            val inner = (width * .055f).coerceAtMost(outer.toFloat())
            translationX = inner + (outer - inner) * arc
        }
    }
}
// Ease out of the upper bend early to clear Rachel's hair, then curl back beneath her.
internal fun pathArc(fraction: Float): Float {
    val t = fraction.coerceIn(0f, 1f)
    val d = if (t < .56f) (.56f - t) / .56f else (t - .56f) / .44f
    return (1f - d * d * (1.36f - .36f * d)).coerceIn(0f, 1f)
}

internal fun ringGap(height: androidx.compose.ui.unit.Dp) =
    ((height - 416.dp) * .25f).coerceIn(22.dp, 64.dp)

internal val JourneyGlyphBackground = Color(0xFF172830)
internal val JourneyGlyphForeground = Color(0xFFF5FCFC)
internal val JourneyCaption = Color(0xFFC1E0E2)
internal val JourneyPopupBackground = Color(0xFF243941)
internal val JourneyBackgroundStops = listOf(Color(0xFF111D24), Color(0xFF172931), Color(0xFF1C343A))
internal val JourneyActivityColors = mapOf(
    JourneyActivity.Recall to Color(0xFFC6B5FF),
    JourneyActivity.Recognition to Color(0xFF83D4E7),
    JourneyActivity.MeaningRating to Color(0xFFF6BA77),
    JourneyActivity.Context to Color(0xFF9FBF66),
)
internal val JourneyCompleteColor = Color(0xFF88DAB4)
internal fun journeyFaceShade(color: Color): Color =
    color.copy(red = color.red * .82f, green = color.green * .85f, blue = color.blue * .87f)

private val JourneyActionText = Color(0xFF142E29)

@Composable
internal fun JourneyHome(app: AppController, importPack: () -> Unit, showMenu: () -> Unit) {
    val courses = rememberSaveableStateHolder()
    courses.SaveableStateProvider(app.course.id) { CoursePath(app, importPack, showMenu) }
}

@Composable
private fun CoursePath(app: AppController, importPack: () -> Unit, showMenu: () -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val menu = LocalDrawerMotion.current
    DisposableEffect(picking, menu) {
        menu?.pickerOpen = picking
        onDispose { menu?.pickerOpen = false }
    }
    var headerHeight by remember { mutableIntStateOf(0) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var highlightedId by remember { mutableStateOf<String?>(null) }
    var highlightRequest by remember { mutableIntStateOf(0) }
    var mascotReacting by remember { mutableStateOf(false) }
    LaunchedEffect(highlightRequest) {
        if (highlightRequest > 0) {
            mascotReacting = true
            delay(620)
            mascotReacting = false
        }
    }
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
    val ticker = rememberBubbleTicker()
    val scope = rememberCoroutineScope()
    val reduced = app.library?.settings?.reducedMotion == true
    var initializedDay by rememberSaveable(app.course.id) { mutableStateOf<Long?>(null) }
    val visibleDay by remember(plans, list, today) {
        derivedStateOf {
            val layout = list.layoutInfo
            val anchor = layout.viewportStartOffset + (layout.viewportEndOffset - layout.viewportStartOffset) / 2
            val nearest = layout.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset + it.size / 2 - anchor) }
            plans.getOrNull(nearest?.index ?: list.firstVisibleItemIndex)?.plan?.day ?: today
        }
    }
    LaunchedEffect(app.course, snapshot, today, planAvailability) {
        if (snapshot != null) app.refreshRecallPath(app.course, app.now)
    }
    BackHandler(picking) { picking = false }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().onSizeChanged { headerHeight = it.height }.heightIn(min = 64.dp).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center) {
            Text("स्मृत्र", Modifier.align(Alignment.CenterStart), color = JourneyCaption,
                fontFamily = WordmarkFont, fontWeight = FontWeight.Bold,
                fontSize = with(LocalDensity.current) { 26.dp.toSp() }, maxLines = 1)
            IconButton(onClick = { picking = false; showMenu() }, modifier = Modifier.align(Alignment.CenterEnd)
                .size(56.dp).semantics { contentDescription = "Menu" }) {
                Canvas(Modifier.size(26.dp)) {
                    val inset = 3.dp.toPx()
                    listOf(.24f, .5f, .76f).forEach { line ->
                        val y = size.height * line
                        drawLine(JourneyGlyphForeground, Offset(inset, y), Offset(size.width - inset, y),
                            strokeWidth = 2.7.dp.toPx(), cap = StrokeCap.Round)
                    }
                }
            }
            val picker = remember { MutableInteractionSource() }
            val held by picker.collectIsPressedAsState()
            val depth = animateFloatAsState(if (held && !reduced) .94f else 1f,
                tween(if (reduced) 0 else 100), label = "Course press")
            FilledTonalButton(onClick = { picking = !picking },
                interactionSource = picker, contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.widthIn(min = 108.dp, max = 174.dp).heightIn(min = 48.dp)
                    .semantics { stateDescription = if (picking) "Courses expanded" else "Courses collapsed" }
                    .graphicsLayer { scaleX = depth.value; scaleY = depth.value }.glassSurface(),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = Color.Transparent, contentColor = JourneyGlyphForeground)) {
                if (LocalDensity.current.fontScale <= 1.3f) {
                    CourseIcon(app.course, compact = true)
                    Spacer(Modifier.width(7.dp))
                }
                Text(app.course.label, fontWeight = FontWeight.Bold)
            }
        }
        Surface(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp).glassSurface(),
            shape = RoundedCornerShape(50),
            color = Color.Transparent) {
            val date = LocalDate.ofEpochDay(visibleDay).format(DateTimeFormatter.ofPattern("MMM d, uuuu"))
            Text(date,
                Modifier.padding(horizontal = 18.dp, vertical = 7.dp), color = JourneyCaption,
                style = MaterialTheme.typography.labelLarge)
        }
        if (plans.isEmpty()) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
                val total = candidates.size
                Box(Modifier.width(146.dp).height(276.dp)) { IdleRachel(today, 146, reduced) }
                Text(when {
                    snapshot == null -> "Opening your course…"
                    total == 0 -> "Start your ${app.course.label} journey"
                    readyCount > 0 -> "Preparing today's activities…"
                    else -> "You're caught up for now"
                }, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold)
                if (snapshot != null && readyCount == 0) {
                    Text(if (total == 0) "Import a word pack to begin practicing." else
                        "Your next review appears when it is due.", textAlign = TextAlign.Center)
                    if (total == 0) GameButton("Import a pack", importPack, Modifier.fillMaxWidth(),
                        reducedMotion = reduced)
                    TextButton(onClick = { picking = true }) { Text("Choose course") }
                }
            }
        } else {
            BoxWithConstraints(Modifier.weight(1f)) {
                val laneMinimum = 146f
                val portraitSize = (maxWidth.value * .54f)
                    .coerceAtMost((maxWidth.value - laneMinimum).coerceIn(0f, 260f)).toInt()
                val portraitHeight = (portraitSize.dp * 2.62f).coerceAtMost(maxHeight * .88f)
                var guard by remember { mutableStateOf<MascotGuard?>(null) }
                val travel = pathTravel(maxHeight)
                val initialOffset = with(LocalDensity.current) {
                    (if (plans.size <= 2) travel.top * .42f else travel.top - ringGap(maxHeight) * .25f).roundToPx()
                }
                LaunchedEffect(plans, today) {
                    if (initializedDay != today && (initializedDay == null || plans.any { it.plan.day == today })) {
                        list.scrollToItem(target, initialOffset)
                        initializedDay = today
                    }
                }
                LazyColumn(state = list, modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = travel.top, bottom = travel.bottom),
                    verticalArrangement = Arrangement.spacedBy(ringGap(maxHeight))) {
                    itemsIndexed(plans, key = { _, node -> node.plan.id }) { index, node ->
                        Column(Modifier.fillMaxWidth()) {
                            Box(Modifier.aroundRachel(list, index, portraitSize)) {
                                RecallNode(ticker, node, selectedId == node.plan.id, guard, list,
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
                }
                Box(Modifier.align(Alignment.CenterStart)
                    .width(portraitSize.dp).height(portraitHeight).onGloballyPositioned { guard = it.mascotGuard() }) {
                    Box(Modifier.align(Alignment.Center).fillMaxSize(.58f)
                    .clickable(interactionSource = null, indication = null, onClickLabel = "Return to today", role = Role.Button) {
                        selectedId = null
                        scope.launch {
                            if (reduced) list.scrollToItem(target) else list.animateScrollToItem(target)
                            highlightedId = plans.getOrNull(target)?.plan?.id
                            highlightRequest++
                        }
                    })
                    val visiblePlans = plans.filter { it.plan.day == visibleDay }
                    val resolved = visiblePlans.sumOf { it.resolved }
                    val total = visiblePlans.sumOf { it.plan.plannedTotal }
                    val celebratory = total > 0 && resolved * 4 >= total * 3
                    IdleRachel(visibleDay, portraitSize, reduced, reacting = celebratory,
                        allowChair = !picking, greeting = mascotReacting, inviting = selectedId != null)
                }
            }
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = picking,
        modifier = Modifier.fillMaxSize().padding(top = with(LocalDensity.current) { headerHeight.toDp() }),
        enter = androidx.compose.animation.fadeIn(tween(if (reduced) 0 else 145)),
        exit = androidx.compose.animation.fadeOut(tween(if (reduced) 0 else 115))
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to Color.Transparent, .12f to Color.Black.copy(.44f), 1f to Color.Black.copy(.58f)))
                .clickable(interactionSource = null, indication = null, onClickLabel = "Close courses") {
                    picking = false
                })
            val arrival = remember { androidx.compose.animation.core.Animatable(if (reduced) 1f else 0f) }
            LaunchedEffect(Unit) { arrival.animateTo(1f, tween(if (reduced) 0 else 195)) }
            // Match the glass lens radius on every corner, including during entry.
            val outline = RoundedCornerShape(28.dp)
            Row(Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp)
                .graphicsLayer {
                    val t = arrival.value
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 0f)
                    scaleX = .94f + .06f * t
                    scaleY = scaleX
                    translationY = -6.dp.toPx() * (1f - t)
                }
                .shadow(10.dp, outline, clip = true)
                .background(JourneyPopupBackground).panelGlass { arrival.value }
                .horizontalScroll(rememberScrollState()).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                journeyCourses.forEach { course ->
                    val selected = app.course == course
                    val shape = RoundedCornerShape(18.dp)
                    Column(Modifier.widthIn(min = 96.dp).clip(shape)
                        .background(if (selected) Color(0x384EBFEE) else Color.Transparent)
                        .border(1.dp, if (selected) Color(0xBB8CE4FA) else Color.Transparent, shape)
                        .selectable(selected, enabled = !app.busy, role = Role.Tab) {
                            picking = false
                            app.chooseCourse(course)
                        }.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        CourseIcon(course)
                        Text(course.label, color = JourneyGlyphForeground, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseIcon(course: JourneyCourse, compact: Boolean = false) {
    val shape = RoundedCornerShape(if (compact) 5.dp else 10.dp)
    val hindi = course.id == "hi"
    Canvas(Modifier.size(if (compact) 28.dp else 54.dp, if (compact) 20.dp else 38.dp)
        .clip(shape).border(1.dp, Color.White.copy(.34f), shape)) {
        val w = size.width
        val h = size.height
        if (hindi) {
            drawRect(Color.White)
            drawRect(Color(0xFFFF9933), size = Size(w, h / 3))
            drawRect(Color(0xFF138808), Offset(0f, h * 2 / 3), Size(w, h / 3))
            val blue = Color(0xFF163B84)
            drawCircle(blue, h * .14f, style = Stroke(h * .03f))
            repeat(12) { i ->
                val angle = i * Math.PI / 12
                val spoke = Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat()) * (h * .13f)
                drawLine(blue, center - spoke, center + spoke, h * .011f)
            }
        } else {
            val red = Color(0xFFCA2548)
            drawRect(Color(0xFF213F87))
            for (color in listOf(Color.White, red)) {
                val stroke = h * if (color == red) .075f else .19f
                drawLine(color, Offset.Zero, Offset(w, h), stroke)
                drawLine(color, Offset(0f, h), Offset(w, 0f), stroke)
            }
            for (color in listOf(Color.White, red)) {
                val stroke = h * if (color == red) .20f else .34f
                drawLine(color, Offset(0f, center.y), Offset(w, center.y), stroke)
                drawLine(color, Offset(center.x, 0f), Offset(center.x, h), stroke)
            }
        }
        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(
            Color.White.copy(.23f), Color.Transparent, Color.Black.copy(.10f))))
    }
}

internal fun drawerAccepts(distance: Float, velocity: Float, threshold: Float) =
    distance >= threshold || (distance >= threshold * .45f && velocity > threshold * 12f)

internal val LocalDrawerMotion = staticCompositionLocalOf<DrawerMotion?> { null }

internal class DrawerMotion(private val scope: kotlinx.coroutines.CoroutineScope, private val reduced: Boolean) {
    var pickerOpen = false
    var fraction by mutableFloatStateOf(0f)
        private set
    var opened by mutableStateOf(false)
        private set
    var moving by mutableStateOf(false)
        private set
    private var job: kotlinx.coroutines.Job? = null

    fun drag(value: Float) {
        moving = true
        fraction = value.coerceIn(0f, 1f)
    }
    fun settle(show: Boolean) {
        job?.cancel()
        opened = show
        val end = if (show) 1f else 0f
        if (reduced || fraction == end) {
            fraction = end
            moving = false
            return
        }
        moving = true
        job = scope.launch {
            androidx.compose.animation.core.animate(fraction, end, animationSpec = tween(195)) { value, _ ->
                fraction = value
            }
            moving = false
        }
    }
}

internal fun Modifier.drawerGesture(enabled: Boolean, drawer: DrawerMotion): Modifier =
    if (!enabled) this else pointerInput(drawer) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val width = size.width.toFloat()
            val edge = 24.dp.toPx()
            val closing = drawer.opened
            if (drawer.moving || drawer.pickerOpen || down.position.x !in edge..(width-edge) ||
                !closing && down.position.x < width / 2) return@awaitEachGesture
            val sign = if (closing) 1 else -1
            val threshold = minOf(64.dp.toPx(), width * .22f)
            val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var dragging = false
            var commit = false
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val point = event.changes.singleOrNull() ?: break
                    if (point.id != down.id || point.isConsumed) break
                    val delta = point.position - down.position
                    val travel = delta.x * sign
                    tracker.addPosition(point.uptimeMillis, point.position)
                    if (!point.pressed) {
                        if (dragging) {
                            point.consume()
                            commit = drawerAccepts(travel, tracker.calculateVelocity().x * sign, threshold)
                        }
                        break
                    }
                    if (!dragging) {
                        if (point.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) break
                        if (delta.getDistance() < viewConfiguration.touchSlop) continue
                        if (travel <= kotlin.math.abs(delta.y) * 1.35f) break
                        dragging = true
                    }
                    point.consume()
                    drawer.drag((if (closing) 1f else 0f) - delta.x / (width * .8f))
                }
            } finally {
                if (dragging) drawer.settle(if (commit) !closing else closing)
            }
        }
    }

@Composable
internal fun JourneyDrawer(app: AppController, importPack: () -> Unit, drawer: DrawerMotion) {
    val dismiss = { drawer.settle(false) }
    BackHandler { dismiss() }
    Box(Modifier.fillMaxSize().semantics { paneTitle = "Menu" },
        contentAlignment = androidx.compose.ui.AbsoluteAlignment.CenterRight) {
        Box(Modifier.matchParentSize().drawBehind { drawRect(Color.Black, alpha = drawer.fraction * .52f) }
            .clickable(interactionSource = null, indication = null, onClickLabel = "Dismiss menu") { dismiss() })
        Surface(Modifier.fillMaxHeight().fillMaxWidth(.8f).graphicsLayer {
            translationX = (1f - drawer.fraction) * size.width
        }, color = JourneyPopupBackground,
            shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)) {
            Column(Modifier.appLight().drawWithContent {
                drawContent()
                val p = drawer.fraction
                drawLine(Color(0xffa4ebff), Offset.Zero, Offset(0f, size.height),
                    4.dp.toPx(), alpha = .34f + 1.6f * p * (1f-p))
            }.verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.glassSurface().padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("स्मृत्र", Modifier.weight(1f), fontFamily = WordmarkFont,
                            style = MaterialTheme.typography.headlineSmall, color = JourneyCaption)
                        IconButton(onClick = { dismiss() }) {
                            Icon(painterResource(R.drawable.ic_close), "Close menu")
                        }
                    }
                    val destinations = listOf(
                        Triple("Home", R.drawable.ic_today, Page.Today),
                        Triple("Progress", R.drawable.ic_progress, Page.Progress),
                        Triple("Library", R.drawable.ic_book, Page.Library),
                    )
                    destinations.forEach { (label, icon, page) ->
                        DrawerRoute(label, icon, app.page == page) { if (drawer.opened && !drawer.moving) { dismiss(); app.navigate(page) } }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    DrawerRoute("Study profile", R.drawable.ic_book) { if (drawer.opened && !drawer.moving) { dismiss(); app.navigate(Page.Courses) } }
                    DrawerRoute("Import a pack", R.drawable.ic_add) { if (drawer.opened && !drawer.moving) { dismiss(); importPack() } }
                    DrawerRoute("Settings", R.drawable.ic_settings) { if (drawer.opened && !drawer.moving) { dismiss(); app.navigate(Page.Settings) } }
            }
        }
    }
}

@Composable
private fun DrawerRoute(label: String, icon: Int, active: Boolean = false, open: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp)
        .then(if (active) Modifier.glassSurface() else Modifier.clip(shape))
        .clickable(role = Role.Button, onClick = open).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(15.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(25.dp), tint = JourneyCaption)
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}
@Composable
private fun RecallNode(ticker: BubbleTicker, node: PlannedJourney, expanded: Boolean, guard: MascotGuard?, list: androidx.compose.foundation.lazy.LazyListState,
    open: () -> Unit, dismiss: () -> Unit,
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
        val activity = JourneyActivity.valueOf(node.plan.mode)
        val color = if (finished) JourneyCompleteColor else JourneyActivityColors.getValue(activity)
        val shadow = when {
            finished -> Color(0xFF386E54)
            contextual -> Color(0xFF4D6231)
            rating -> Color(0xFF8A4C2F)
            recognition -> Color(0xFF367187)
            else -> Color(0xFF665394)
        }
        val motion = !reducedMotion && android.animation.ValueAnimator.areAnimatorsEnabled() &&
            !androidx.compose.ui.platform.LocalContext.current.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode
        val halo = animateFloatAsState(if (highlighted || expanded) 1f else 0f,
            tween(if (!motion) 0 else 220), label = "Highlighted activity")
        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val progress = animateFloatAsState(resolved.toFloat() / total,
            tween(if (!motion) 0 else 320), label = "Activity progress")
        val density = LocalDensity.current
        val margin = with(density) { 10.dp.roundToPx() }
        val seed = node.plan.id.hashCode()
        val coveredFrom = LocalCoveredFrom.current
        var covered by remember(coveredFrom) { mutableStateOf(false) }
        val scrolling = list.isScrollInProgress
        val phase = ticker.bubbleClock(motion && !finished && !scrolling && !covered, seed)
        var circleTop by remember { mutableIntStateOf(Int.MIN_VALUE) }
        val diameter = with(density) { 98.dp.roundToPx() }
        val pointer = with(density) { pointerDepth.roundToPx() }
        val ready = guard?.takeIf { !scrolling && circleTop != Int.MIN_VALUE }
        val slot = ready?.bestSlot(circleTop, diameter, margin, pointer)
        val shift = if (slot == null) ready?.clearance(circleTop, diameter, margin, pointer) else null
        val scope = rememberCoroutineScope()
        val action = if (shift != null && list.canScrollBackward) {
            Modifier.combinedClickable(interactionSource = interaction, indication = null, role = Role.Button,
                onClick = {}, onDoubleClick = {
                    // Move the ring down, leaving selection for a separate tap.
                    scope.launch {
                        if (motion) list.animateScrollBy(-shift.toFloat(), tween(260))
                        else list.scrollBy(-shift.toFloat())
                    }
                })
        } else Modifier.clickable(interactionSource = interaction, indication = null,
            role = Role.Button, enabled = slot != null, onClick = open)
        LaunchedEffect(expanded, slot == null) {
            if (expanded && slot == null) dismiss()
        }
        Column(Modifier.width(112.dp)
            .semantics {
                contentDescription = "$title, $resolved of $total completed" +
                    (if (finished && (recognition || contextual)) ", ${node.slots.count { it.recognized == true }} correct" else "") +
                    (if (!node.plan.activity.startsWith("Extra") && resolved > node.completedThatDay) ", ${node.completedThatDay} on this day" else "")
            }.then(action)
            .padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(Modifier.size(98.dp).activityLight(phase, color, seed).onGloballyPositioned {
                circleTop = it.positionInWindow().y.roundToInt()
                if (coveredFrom.isFinite()) {
                    covered = it.localToScreen(Offset.Zero).x - 10f * density.density >= coveredFrom
                }
            }.drawBehind {
                val stroke = 8.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(inset, inset)
                val ring = Stroke(stroke, cap = StrokeCap.Round)
                drawArc(color.copy(alpha = .25f), -90f, 360f, false, topLeft, arcSize, style = ring)
                if (progress.value > 0f) {
                    drawArc(color, -90f, progress.value * 360f, false, topLeft, arcSize, style = ring)
                }
                if (progress.value in 0.001f..0.999f && motion && progress.value != resolved.toFloat() / total) {
                    drawArc(Color.White, -98f + progress.value * 360f, 8f, false, topLeft, arcSize, style = ring)
                }
                if (halo.value > 0f) drawCircle(color, radius = size.minDimension / 2 + 3.dp.toPx(),
                    alpha = halo.value, style = Stroke(2.dp.toPx()))
            }) {
                GameSurface(color, shadow, pressed || expanded, !motion,
                    Modifier.align(Alignment.Center).width(72.dp), androidx.compose.foundation.shape.CircleShape, lip = 6.dp) {
                    Box(Modifier.size(72.dp).clip(androidx.compose.foundation.shape.CircleShape).appLight(3).bubbleDome(phase), contentAlignment = Alignment.Center) {
                    Text(when {
                        finished -> "✓"
                        contextual -> "✦"
                        rating -> "◆"
                        recognition -> "≋"
                        else -> "↺"
                    }, fontSize = with(LocalDensity.current) { 30.dp.toSp() }, color = JourneyGlyphBackground,
                        fontWeight = FontWeight.Black, modifier = Modifier.liveGlyph(phase).clearAndSetSemantics {})
                    }
                }
                val popupMotion = remember { androidx.compose.animation.core.MutableTransitionState(false) }
                popupMotion.targetState = expanded
                if (slot != null && (popupMotion.currentState || popupMotion.targetState)) {

                    val position = remember(margin, slot) { JourneyPopupPosition(margin, slot) }
                    val transition = androidx.compose.animation.core.rememberTransition(popupMotion, label = "Activity popup")
                    val arrival = transition.animateFloat(transitionSpec = {
                        tween(if (!motion) 0 else if (targetState) PANEL_IN_MS else PANEL_OUT_MS,
                            easing = androidx.compose.animation.core.LinearEasing)
                    }, label = "Attached card") { if (it) 1f else 0f }
                    var detail by remember(slot, density.fontScale) { mutableStateOf(false) }
                    val body: @Composable () -> Unit = {
                        val tight = slot.height < with(density) { 196.dp.roundToPx() }
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (tight) 8.dp else 12.dp),
                            verticalArrangement = Arrangement.spacedBy(if (tight) 4.dp else 6.dp)) {
                            Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold)
                            Text(activityDescription(activity), color = Color(0xffedF6ff),
                                style = MaterialTheme.typography.bodyLarge)
                            if (!dateAvailable) Text("Available on the scheduled day.", color = JourneyCaption)
                            val primary = when {
                                !dateAvailable -> "Not available"
                                finished && review == null -> "Close"
                                finished -> "Review"
                                resolved == 0 -> "Start"
                                else -> "Continue"
                            }
                            GameButton(primary, if (finished) review ?: dismiss else start,
                                Modifier.fillMaxWidth(), enabled = dateAvailable && expanded,
                                reducedMotion = !motion, face = color, ink = JourneyActionText)
                            if (finished && extra != null && dateAvailable) {
                                OutlinedButton(onClick = extra, enabled = expanded,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, color),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                    Text("Extra work", color = Color.White)
                                }
                            }
                        }
                    }
                    if (detail) {
                        if (expanded) ActivityDetails(dismiss, body)
                    } else Popup(position, onDismissRequest = dismiss, properties = PopupProperties(focusable = true)) {
                        // Measure the full, unscrolled surface. Never place a partially visible action.
                        Box(Modifier.layout { measurable, limits ->
                            val card = measurable.measure(limits.copy(maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
                            if (card.height > minOf(slot.height, limits.maxHeight)) {
                                detail = true
                                layout(1, 1) {}
                            } else layout(card.width, card.height) { card.place(0, 0) }
                        }.padding(top = if (slot.below) pointerDepth else 0.dp)
                            .pointerInput(Unit) {
                                detectVerticalDragGestures { change, _ -> change.consume() }
                            }) {
                            Surface(Modifier.widthIn(max = 480.dp).fillMaxWidth(.91f)
                                .graphicsLayer {
                                    val t = arrival.value
                                    val growth = if (expanded) panelGrowth(t) else t * t
                                    alpha = (growth * 4f).coerceIn(0f, 1f)
                                    scaleX = .04f + .96f * growth
                                    scaleY = scaleX
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                                        ((position.pointer?.x ?: 0) / size.width).coerceIn(0f, 1f),
                                        if (slot.below) 0f else 1f)
                                }, shape = RoundedCornerShape(22.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = .84f)),
                                color = JourneyPopupBackground, shadowElevation = 6.dp) {
                                Box(Modifier.panelGlass { arrival.value }
                                    .background(Color(0x44102032)).drawBehind {
                                        val x = position.pointer?.x?.toFloat() ?: size.width / 2
                                        val y = if (slot.below) 0f else size.height
                                        val spread = (14f + 16f * arrival.value).dp.toPx()
                                        drawLine(color, Offset(x-spread,y), Offset(x+spread,y),
                                            6.dp.toPx(), StrokeCap.Round)
                                    }) { body() }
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
    var reactionRequest by remember(origin?.id) { mutableIntStateOf(0) }
    var reacting by remember(origin?.id) { mutableStateOf(false) }
    LaunchedEffect(reactionRequest) {
        if (reactionRequest > 0) {
            reacting = true
            delay(620)
            reacting = false
        }
    }
    val list = rememberLazyListState()
    val ticker = rememberBubbleTicker()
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
            val laneMinimum = 146f
            val portraitSize = (maxWidth.value * .54f)
                .coerceAtMost((maxWidth.value - laneMinimum).coerceIn(0f, 260f)).toInt()
            val portraitHeight = (portraitSize.dp * 2.62f).coerceAtMost(maxHeight * .88f)
            var guard by remember { mutableStateOf<MascotGuard?>(null) }
            val travel = pathTravel(maxHeight)
            val initialOffset = with(LocalDensity.current) { (travel.top * .42f).roundToPx() }
            var positioned by rememberSaveable(origin?.id) { mutableStateOf(false) }
            LaunchedEffect(packs.isNotEmpty()) {
                if (packs.isNotEmpty() && !positioned) {
                    list.scrollToItem(0, initialOffset)
                    positioned = true
                }
            }
            LazyColumn(state = list, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = travel.top, bottom = travel.bottom),
                verticalArrangement = Arrangement.spacedBy(ringGap(maxHeight))) {
                itemsIndexed(packs, key = { _, pack -> pack.plan.id }) { index, pack ->
                    Box(Modifier.aroundRachel(list, index, portraitSize)) {
                        val targetIndex = if (current >= 0) current else packs.lastIndex
                        RecallNode(ticker, pack, expanded == pack.plan.id, guard, list, open = { expanded = pack.plan.id },
                            dismiss = { expanded = null }, start = { expanded = null; app.startJourney(pack) },
                            highlighted = reacting && index == targetIndex, reducedMotion = reduced)
                    }
                }
            }
            Box(Modifier.align(Alignment.CenterStart)
                .width(portraitSize.dp).height(portraitHeight).onGloballyPositioned { guard = it.mascotGuard() }) {
                Box(Modifier.align(Alignment.Center).fillMaxSize(.58f).clickable(enabled = packs.isNotEmpty(),
                interactionSource = null, indication = null,
                onClickLabel = "Return to the latest pack", role = Role.Button) {
                expanded = null
                reactionRequest++
                scope.launch {
                    val index = if (current >= 0) current else packs.lastIndex
                    if (reduced) list.scrollToItem(index) else list.animateScrollToItem(index)
                }
            })
                IdleRachel(origin?.day ?: LocalRachelDay.current ?: 0L, portraitSize, reduced, reacting = reacting, inviting = expanded != null)
            }
        }
    }
}

internal data class JourneyPopupPointer(val x: Int, val pointsUp: Boolean)

internal fun activityDescription(activity: JourneyActivity) = when (activity) {
    JourneyActivity.Context -> "Practice the word in a sentence or dialogue."
    JourneyActivity.MeaningRating -> "Rate how well you remember the meaning."
    JourneyActivity.Recognition -> "Choose the meaning of the word."
    else -> "Remember the word from its meaning."
}

@Composable
private fun ActivityDetails(close: () -> Unit, content: @Composable () -> Unit) {
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = JourneyPopupBackground) {
            Column(Modifier.appLight().safeDrawingPadding()) {
                TextButton(onClick = close, modifier = Modifier.heightIn(min = 48.dp)) { Text("Back", color = Color.White) }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center) {
                    Box(Modifier.padding(12.dp).glassSurface()) { content() }
                }
            }
        }
    }
}

internal data class PopupSlot(val top: Int, val bottom: Int, val below: Boolean) {
    val height get() = bottom - top
}

private val pointerDepth = 6.dp
// Use the fitted portrait rather than the surrounding layout height.
private fun LayoutCoordinates.mascotGuard(): MascotGuard {
    val center = positionInWindow().y.roundToInt() + size.height / 2
    val fitted = minOf(size.height, (size.width * 560f / 352f).roundToInt())
    val viewport = parentLayoutCoordinates ?: this
    return fittedMascotGuard(center, fitted,
        viewport.positionInWindow().y.roundToInt() + viewport.size.height)
}

// The inviting portrait has its waistband 35% down the
// fitted canvas, independent of screen padding.
internal fun fittedMascotGuard(center: Int, fittedHeight: Int, floor: Int): MascotGuard {
    val head = center - fittedHeight / 2
    return MascotGuard(head, head + (fittedHeight * .35f).roundToInt(), floor)
}

internal data class PathTravel(val top: androidx.compose.ui.unit.Dp, val bottom: androidx.compose.ui.unit.Dp)

// Leading and trailing space let even a single activity cross the safe band.
// At either limit the end circle remains fully inside the viewport.
internal fun pathTravel(height: androidx.compose.ui.unit.Dp): PathTravel {
    val limit = (height - 108.dp).coerceAtLeast(0.dp)
    val top = maxOf(height * .435f, height * .5f - 72.dp).coerceAtMost(limit)
    return PathTravel(top, (height * .61f).coerceAtMost(limit))
}

internal data class MascotGuard(val head: Int, val waist: Int, val floor: Int) {
    fun bestSlot(circleTop: Int, diameter: Int, gap: Int, pointer: Int): PopupSlot? {
        if (circleTop + diameter + gap + pointer < waist || circleTop + diameter / 2 >= floor) return null
        val lower = PopupSlot(circleTop + diameter + gap, floor - gap, true)
        val upper = PopupSlot(waist, circleTop - gap, false)
        return if (lower.height - pointer >= upper.height) lower else upper
    }

    fun clearance(circleTop: Int, diameter: Int, gap: Int, pointer: Int): Int? {
        val target = waist - diameter - gap - pointer
        if (circleTop >= target || slot(target, diameter, gap, pointer) == null) return null
        return target - circleTop
    }

    fun slot(circleTop: Int, diameter: Int, gap: Int, pointer: Int): PopupSlot? {
        // Never move a panel away from the tapped ring to avoid the mascot.
        // Manual scrolling and double-tap positioning use the same threshold.
        val tip = circleTop + diameter + gap
        // Only the full-width card crosses the portrait. Its pointer is beside Rachel.
        if (tip + pointer < waist || circleTop + diameter / 2 >= floor) return null
        val lower = PopupSlot(tip, floor - gap, true)
        val minimum = minOf(gap * 7, ((floor - waist) * .7f).toInt()).coerceAtLeast(gap * 5)
        if (lower.height >= minimum) return lower
        // A low ring may also have room directly above it, below the waist.
        val upper = PopupSlot(waist - pointer, circleTop - gap, false)
        return upper.takeIf { it.height >= minimum }
    }
}

internal class JourneyPopupPosition(private val margin: Int, private val slot: PopupSlot? = null) : PopupPositionProvider {
    var pointer by mutableStateOf<JourneyPopupPointer?>(null)
        private set

    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
        layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
        val maxY = (windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin)
        val centered = anchorBounds.center.x - popupContentSize.width / 2
        val below = anchorBounds.bottom + margin
        val above = anchorBounds.top - popupContentSize.height - margin
        val placeBelow = slot?.below ?: (below <= maxY || above < margin && anchorBounds.top < windowSize.height - anchorBounds.bottom)
        val x = centered.coerceIn(margin, maxX)
        val y = when {
            slot == null -> (if (placeBelow) below else above).coerceIn(margin, maxY)
            placeBelow -> slot.top
            else -> slot.bottom - popupContentSize.height
        }
        pointer = JourneyPopupPointer(anchorBounds.center.x - x, pointsUp = placeBelow)
        return IntOffset(x, y)
    }
}

@Composable
internal fun CoursePicker(app: AppController) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TextButton(onClick = { app.navigate(Page.Today) }) { Text("Back") }
        Text("Study profile", style = MaterialTheme.typography.headlineLarge)
        Text(if (app.isJourneyDemo) "Demo library" else "Personal library",
            style = MaterialTheme.typography.titleMedium, color = JourneyCaption)
        if (app.isJourneyDemo) {
            var confirm by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { confirm = true }, enabled = !app.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text("Reset demo progress")
            }
            if (confirm) AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text("Start all demo activities over?") },
                text = { Text("Clear answers, review history and saved lessons for every demo course. Keep vocabulary and settings. Your personal library stays unchanged.") },
                confirmButton = {
                    TextButton(onClick = { confirm = false; app.resetDemoProgress() }) { Text("Reset activities") }
                },
                dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
            )
        }
        OutlinedButton(onClick = app::switchProfile, enabled = !app.busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(if (app.isJourneyDemo) "Open personal library" else "Open demo library")
        }
    }
}
