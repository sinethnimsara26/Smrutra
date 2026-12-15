package com.smrutra.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable
internal fun JourneyHome(app: AppController, importPack: () -> Unit) {
    val courses = rememberSaveableStateHolder()
    courses.SaveableStateProvider(app.course.id) { CoursePath(app, importPack) }
}

@Composable
private fun CoursePath(app: AppController, importPack: () -> Unit) {
    var menu by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val today = localDay(app.now)
    val plans = app.recallPath
    val selected = plans.firstOrNull { it.plan.id == selectedId }
    val target = plans.indexOfLast { it.plan.day == today }.coerceAtLeast(0)
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val reduced = app.library?.settings?.reducedMotion == true
    var initialized by rememberSaveable(app.course.id) { mutableStateOf(false) }
    val visibleDay by remember(plans, list, today) {
        derivedStateOf { plans.getOrNull(list.firstVisibleItemIndex)?.plan?.day ?: today }
    }
    LaunchedEffect(app.course, app.library, today) {
        if (app.library != null) app.refreshRecallPath(app.course, app.now)
    }
    LaunchedEffect(plans, initialized) {
        if (!initialized && plans.isNotEmpty()) {
            list.scrollToItem(target)
            initialized = true
        }
    }
    BackHandler(menu) { menu = false }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("स्मृत्र", Modifier.weight(1f), fontFamily = WordmarkFont,
                style = MaterialTheme.typography.headlineMedium)
            FilledTonalButton(onClick = { app.navigate(Page.Courses) }) { Text(app.course.label) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                TextButton(onClick = { menu = true }) { Text("Menu") }
            }
        }
        Text(LocalDate.ofEpochDay(visibleDay).format(DateTimeFormatter.ofPattern("MMM d, uuuu")),
            Modifier.align(Alignment.CenterHorizontally).padding(6.dp), color = Color(0xFFE2CBFF))
        if (plans.isEmpty()) {
            Text(if (app.library == null) "Opening your course…" else "No recall activity available today",
                Modifier.padding(24.dp))
        } else {
            Box(Modifier.weight(1f)) {
                LazyColumn(state = list, modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 122.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    itemsIndexed(plans, key = { _, node -> node.plan.id }) { index, node ->
                        val complete = node.resolved == node.plan.plannedTotal
                        Box(Modifier.fillMaxWidth(), contentAlignment = if (index % 2 == 0) Alignment.CenterStart else Alignment.CenterEnd) {
                            Column(Modifier.widthIn(max = 144.dp).clip(CircleShape)
                                .background(Brush.verticalGradient(listOf(Color(0xFF68459C), Color(0xFF2F2254))))
                                .border(2.dp, Color(0xFFBFA7E9), CircleShape)
                                .clickable(role = Role.Button) { selectedId = node.plan.id }
                                .padding(horizontal = 22.dp, vertical = 22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(if (complete) "✓ Recall" else "Recall", fontWeight = FontWeight.Bold)
                                Text("${node.resolved} / ${node.plan.plannedTotal}")
                            }
                        }
                    }
                }
                Box(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp)
                    .clickable(onClickLabel = "Return to today", role = Role.Button) {
                        scope.launch { if (reduced) list.scrollToItem(target) else list.animateScrollToItem(target) }
                    }) {
                    CastPortrait(guides.first(), Expressions.authored("relationship.teasing"), reduced, 110)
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
    if (selected != null) {
        val finished = selected.resolved == selected.plan.plannedTotal
        AlertDialog(onDismissRequest = { selectedId = null }, title = { Text("Recall") },
            text = { Text("${selected.resolved} of ${selected.plan.plannedTotal} resolved · ${selected.completedThatDay} on this day") },
            confirmButton = {
                TextButton(onClick = {
                    selectedId = null
                    if (!finished) app.startJourney(selected)
                }) { Text(if (finished) "Close" else if (selected.resolved == 0) "Start" else "Continue") }
            })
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
