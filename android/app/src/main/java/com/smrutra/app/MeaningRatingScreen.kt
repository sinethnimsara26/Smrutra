package com.smrutra.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.UUID

private fun choiceKey(choice: String): String = UUID.nameUUIDFromBytes(choice.toByteArray()).toString()

private val grades = listOf("Again", "Hard", "Good", "Easy")

@Composable
internal fun MeaningRatingScreen(app: AppController) {
    val plan = app.meaningPlan ?: return
    val recognition = plan.plan.mode == JourneyActivity.Recognition.name
    val checkpoint = plan.checkpoint
    var ordinal by rememberSaveable(plan.plan.id) {
        mutableIntStateOf(checkpoint?.ordinal ?: plan.slots.indexOfFirst { !it.resolved })
    }
    val draft = checkpoint?.takeIf { it.ordinal == ordinal }
    var revealed by rememberSaveable(plan.plan.id, ordinal) { mutableStateOf(draft?.fullAnswer == true) }
    var selection by rememberSaveable(plan.plan.id, ordinal) {
        mutableStateOf(draft?.answer?.takeIf(String::isNotEmpty))
    }
    val slot = plan.slots.getOrNull(ordinal)
    SideEffect {
        if (slot != null) app.persistAuxiliaryDraft(slot, selection.orEmpty(), 0, revealed)
    }
    val close = { app.closeMeaning(slot, revealed, selection) }
    BackHandler { close() }
    val continueLesson = {
        app.advanceMeaning { ordinal = plan.slots.indexOfFirst { !it.resolved } }
    }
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
        onClose = close) {
        if (slot == null) {
            Text(if (plan.plan.activity.startsWith("Replay")) "Review complete" else "Activity complete", style = MaterialTheme.typography.headlineLarge)
            if (plan.resolved == plan.plan.plannedTotal) {
                RachelCelebration(app, "meaning-complete:${plan.plan.id}", FeedbackEvent.Complete, reduced)
            }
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
            if (slot.recognized != true) CastPortrait(guides.first(), Expressions.resolve(pose), reduced, 84)
            Text(item.form, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
        }
        if (recognition) {
            val library = app.library
            val choices = remember(library, item) {
                slot.recognitionChoices ?: RecognitionBank(library?.items.orEmpty().filter { app.course.includes(it.language) }).choices(item)
            }
            if (choices != null) {
                val selectedChoice = choices.firstOrNull { choiceKey(it) == selection }
                val result = slot.recognized
                choices.forEach { choice ->
                    val correctChoice = result != null && choice == item.meaning
                    val incorrectChoice = result == false && choice == selectedChoice
                    val border = when {
                        correctChoice -> BorderStroke(2.dp, IdentitySuccess)
                        incorrectChoice -> BorderStroke(2.dp, MaterialTheme.colorScheme.error)
                        choice == selectedChoice -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                        else -> null
                    }
                    if (result == null) {
                        OutlinedButton(onClick = { selection = choiceKey(choice) }, enabled = !app.busy,
                            border = border ?: ButtonDefaults.outlinedButtonBorder(enabled = !app.busy),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .semantics { selected = choice == selectedChoice }) {
                            Text(choice)
                        }
                    } else {
                        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, border = border,
                            color = MaterialTheme.colorScheme.surfaceVariant) {
                            Text(when {
                                correctChoice -> "Correct answer · $choice"
                                incorrectChoice -> "Your answer · $choice"
                                else -> choice
                            }, Modifier.padding(14.dp))
                        }
                    }
                }
                if (result == null) {
                    Button(onClick = { selectedChoice?.let { app.recognizeMeaning(slot, it) } },
                        enabled = selectedChoice != null && !app.busy, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Check answer")
                    }
                } else {
                    LessonAnswerFeedback(result, reduced) {
                        if (result) RachelCelebration(app, "meaning:${plan.plan.id}:${slot.ordinal}",
                            FeedbackEvent.Correct, reduced, "You matched the word to its meaning.")
                        else Text("${item.form} means ${item.meaning}.")
                    }
                    Button(onClick = continueLesson, enabled = !app.busy,
                        modifier = Modifier.heightIn(min = 48.dp)) { Text("Continue") }
                }
            } else if (slot.recognized != null) {
                LessonAnswerFeedback(slot.recognized, reduced) { Text(item.meaning) }
                Button(onClick = continueLesson, enabled = !app.busy,
                    modifier = Modifier.heightIn(min = 48.dp)) { Text("Continue") }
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
                Button(onClick = continueLesson, enabled = !app.busy,
                    modifier = Modifier.heightIn(min = 48.dp)) { Text("Continue") }
            }
        }
    }
}
