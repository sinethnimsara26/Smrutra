package com.smrutra.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val grades = listOf("Again", "Hard", "Good", "Easy")

@Composable
internal fun MeaningRatingScreen(app: AppController) {
    val plan = app.meaningPlan ?: return
    val recognition = plan.plan.activity == JourneyActivity.Recognition.name
    var ordinal by rememberSaveable(plan.plan.id) { mutableIntStateOf(plan.slots.indexOfFirst { !it.resolved }) }
    var revealed by rememberSaveable(plan.plan.id, ordinal) { mutableStateOf(false) }
    var selection by rememberSaveable(plan.plan.id, ordinal) { mutableStateOf<String?>(null) }
    val slot = plan.slots.getOrNull(ordinal)
    val item = slot?.let { saved ->
        app.library?.items?.firstOrNull { it.id == saved.itemId && it.revision == saved.itemRevision }
    }
    val reduced = app.library?.settings?.reducedMotion == true
    val pose = when {
        slot?.recognized == true -> "correct"
        slot?.recognized == false -> "try_again"
        else -> when (slot?.selfRating) {
        "Again" -> "try_again"
        "Hard" -> "assisted"
        "Good" -> "correct"
        "Easy" -> "celebrate"
        else -> "neutral"
        }
    }
    LessonShell(plan.resolved, plan.plan.plannedTotal, reduced, !app.busy, "Close lesson",
        onClose = { app.navigate(Page.Today) }) {
        if (slot == null) {
            Text("Activity complete", style = MaterialTheme.typography.headlineLarge)
            if (recognition) Text("${plan.slots.count { it.recognized == true }} correct of ${plan.resolved}")
            else grades.forEach { grade -> Text("$grade · ${plan.slots.count { it.selfRating == grade }}") }
            return@LessonShell
        }
        if (item == null) {
            Text("This question has changed since the activity was planned.")
            return@LessonShell
        }
        Text(if (recognition) "Choose the meaning" else "Recall the meaning",
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            CastPortrait(guides.first(), Expressions.resolve(pose), reduced, 84)
            Text(item.form, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
        }
        if (recognition) {
            val library = app.library
            val choices = remember(library, item) {
                RecognitionBank(library?.items.orEmpty().filter { app.course.includes(it.language) }).choices(item)
            }
            if (slot.recognized != null) {
                DeckSurface(if (slot.recognized) 1 else 2) {
                    Text(if (slot.recognized) "Correct" else "Not quite")
                    Text(item.meaning, style = MaterialTheme.typography.titleLarge)
                }
                Button(onClick = { ordinal = plan.slots.indexOfFirst { !it.resolved } }) { Text("Continue") }
            } else if (choices != null) {
                choices.forEach { choice ->
                    OutlinedButton(onClick = { selection = choice }, enabled = !app.busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (choice == selection) "Selected · $choice" else choice)
                    }
                }
                Button(onClick = { selection?.let { app.recognizeMeaning(slot, it) } },
                    enabled = selection != null && !app.busy, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Check answer")
                }
            } else Text("This question no longer has enough distinct answer choices.")
        } else if (!revealed && slot.selfRating == null) {
            Button(onClick = { revealed = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Show answer") }
        } else {
            DeckSurface(2) {
                Text(item.meaning, style = MaterialTheme.typography.titleLarge)
                val examples = org.json.JSONArray(item.examples)
                if (examples.length() > 0) Text(examples.getString(0))
            }
            if (slot.selfRating == null) {
                Text("How easily did the meaning come to mind?")
                grades.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { grade ->
                            FilledTonalButton(onClick = { app.rateMeaning(slot, grade) }, enabled = !app.busy,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(grade) }
                        }
                    }
                }
            } else {
                Text("You rated this ${slot.selfRating}.")
                Button(onClick = { ordinal = plan.slots.indexOfFirst { !it.resolved } },
                    modifier = Modifier.heightIn(min = 48.dp)) { Text("Continue") }
            }
        }
    }
}
