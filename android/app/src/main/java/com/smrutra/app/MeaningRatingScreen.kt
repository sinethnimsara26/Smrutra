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
    var savedOrdinal by rememberSaveable(plan.plan.id) {
        mutableIntStateOf(checkpoint?.ordinal ?: plan.slots.indexOfFirst { !it.resolved })
    }
    val ordinal = savedOrdinal.takeIf { it in plan.slots.indices }
        ?: plan.slots.indexOfFirst { !it.resolved }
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
        app.advanceMeaning { savedOrdinal = plan.slots.indexOfFirst { !it.resolved } }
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
    val library = app.library
    val choices = remember(library, slot, item) {
        if (!recognition || item == null) null
        else slot.recognitionChoices ?: RecognitionBank(library?.items.orEmpty()
            .filter { app.course.includes(it.language) }).choices(item)
    }
    val selectedChoice = choices?.firstOrNull { choiceKey(it) == selection }
    val footerLabel = when {
        item == null -> null
        slot.resolved -> "Continue"
        recognition && choices != null -> "Check answer"
        !recognition && !revealed -> "Show answer"
        else -> null
    }
    LessonShell(plan.resolved, plan.plan.plannedTotal, reduced, !app.busy, "Close lesson",
        onClose = close,
        footer = footerLabel?.let { label ->
            {
                GameButton(label, onClick = {
                    when (label) {
                        "Continue" -> continueLesson()
                        "Check answer" -> if (slot != null && selectedChoice != null)
                            app.recognizeMeaning(slot, selectedChoice)
                        "Show answer" -> revealed = true
                    }
                }, modifier = Modifier.fillMaxWidth(),
                    enabled = !app.busy && (label != "Check answer" || selectedChoice != null),
                    reducedMotion = reduced)
            }
        }) {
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
            if (slot.recognized != true) CastPortrait(guides.first(), Expressions.resolve(pose), reduced,
                if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f) 92 else 170)
            Text(item.form, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
        }
        if (recognition) {
            if (choices != null) {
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
                        GameButton(choice, { selection = choiceKey(choice) },
                            Modifier.fillMaxWidth().semantics { selected = choice == selectedChoice },
                            enabled = !app.busy, reducedMotion = reduced,
                            face = if (choice == selectedChoice) androidx.compose.ui.graphics.Color(0xFF62867F)
                                else androidx.compose.ui.graphics.Color(0xFF345057),
                            ink = JourneyGlyphForeground, selected = choice == selectedChoice)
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
                if (result != null) {
                    LessonAnswerFeedback(result, reduced) {
                        if (result) RachelCelebration(app, "meaning:${plan.plan.id}:${slot.ordinal}",
                            FeedbackEvent.Correct, reduced, "You matched the word to its meaning.")
                        else Text("Meaning · ${item.meaning}")
                    }
                }
            } else if (slot.recognized != null) {
                LessonAnswerFeedback(slot.recognized, reduced) { Text(item.meaning) }
            } else Text("This question no longer has enough distinct answer choices.")
        } else if (revealed || slot.selfRating != null) {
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
                            GameButton(grade, { app.rateMeaning(slot, grade) },
                                Modifier.weight(1f), enabled = !app.busy, reducedMotion = reduced)
                        }
                    }
                }
            } else {
                Text("You rated this ${slot.selfRating}.")
            }
        }
    }
}
