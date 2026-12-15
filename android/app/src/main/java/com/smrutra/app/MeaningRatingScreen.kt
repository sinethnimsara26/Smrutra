package com.smrutra.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
    var ordinal by rememberSaveable(plan.plan.id) { mutableIntStateOf(plan.slots.indexOfFirst { !it.resolved }) }
    var revealed by rememberSaveable(plan.plan.id, ordinal) { mutableStateOf(false) }
    val slot = plan.slots.getOrNull(ordinal)
    val item = slot?.let { saved ->
        app.library?.items?.firstOrNull { it.id == saved.itemId && it.revision == saved.itemRevision }
    }
    val reduced = app.library?.settings?.reducedMotion == true
    val pose = when (slot?.selfRating) {
        "Again" -> "try_again"
        "Hard" -> "assisted"
        "Good" -> "correct"
        "Easy" -> "celebrate"
        else -> "neutral"
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TextButton(onClick = { app.navigate(Page.Today) }, enabled = !app.busy) { Text("Close") }
        LinearProgressIndicator(progress = { plan.resolved.toFloat() / plan.plan.plannedTotal },
            modifier = Modifier.fillMaxWidth())
        Text("${plan.resolved} of ${plan.plan.plannedTotal} rated")
        if (slot == null) {
            Text("Activity complete", style = MaterialTheme.typography.headlineLarge)
            grades.forEach { grade -> Text("$grade · ${plan.slots.count { it.selfRating == grade }}") }
            return@Column
        }
        if (item == null) {
            Text("This question has changed since the activity was planned.")
            return@Column
        }
        Text("Recall the meaning", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            CastPortrait(guides.first(), Expressions.resolve(pose), reduced, 84)
            Text(item.form, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
        }
        if (!revealed && slot.selfRating == null) {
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
