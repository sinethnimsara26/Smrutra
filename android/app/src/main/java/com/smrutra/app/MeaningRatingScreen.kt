package com.smrutra.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.UUID
import androidx.compose.ui.graphics.Color

private fun choiceKey(choice: String): String = UUID.nameUUIDFromBytes(choice.toByteArray()).toString()

internal data class RatingStyle(val accent: Color, val cheer: String)
internal val ratingStyles = linkedMapOf(
    "Again" to RatingStyle(Color(0xFFFF898D), "Keep going!"),
    "Hard" to RatingStyle(Color(0xFFFFBC63), "Great effort!"),
    "Good" to RatingStyle(Color(0xFF65CCFF), "Looking good!"),
    "Easy" to RatingStyle(Color(0xFF89ED72), "You’re flying!")
)
private val grades = ratingStyles.keys.toList()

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
    val rating = slot?.selfRating?.let(ratingStyles::get)
    val celebrate = slot?.recognized == true || rating != null
    val reward = key(plan.plan.id, ordinal) {
        val unanswered = remember { slot?.resolved == false }
        responsePhase(unanswered && celebrate && !reduced)
    }
    val pose = when {
        slot?.recognized == true -> "correct"
        slot?.recognized == false -> "try_again"
        recognition && selection != null -> "hint"
        else -> when (slot?.selfRating) {
        "Again" -> "gesture.hand_heart"
        "Hard" -> "gesture.high_five"
        "Good" -> "gesture.thumbs_up"
        "Easy" -> "face.laughter"
        else -> if (revealed) "gesture.hands_clasped" else "neutral"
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
                val result = slot?.recognized
                if (label == "Continue" && rating != null) {
                    LessonResponseDock(true, reduced, rating.cheer, null, !app.busy, continueLesson,
                        rewardClock = reward, ratingAccent = rating.accent)
                } else if (label == "Continue" && result != null) {
                    androidx.compose.runtime.key(slot?.ordinal) {
                        LessonResponseDock(result, reduced, if (result) listOf("Nicely done!", "You got it!", "Excellent!")[slot.ordinal % 3] else "Not quite",
                            if (result) null else item?.meaning, !app.busy, continueLesson, rewardClock = reward)
                    }
                } else {
                    val ready = label != "Check answer" || selectedChoice != null
                    LessonAction(label, onClick = {
                        when (label) {
                            "Continue" -> continueLesson()
                            "Check answer" -> if (slot != null && selectedChoice != null)
                                app.recognizeMeaning(slot, selectedChoice)
                            "Show answer" -> revealed = true
                        }
                    }, modifier = Modifier.fillMaxWidth(),
                        enabled = !app.busy && ready, ready = ready)
                }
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
        val density = androidx.compose.ui.platform.LocalDensity.current
        val portraitSize = if (density.fontScale > 1.25f) 92 else 158
        val style = MaterialTheme.typography.headlineMedium
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val available = with(density) { (maxWidth - portraitSize.dp - 36.dp).roundToPx() }
            val naturalWidth = measurer.measure(item.form, style, softWrap = false).size.width
            if (naturalWidth <= available) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    key(slot.ordinal) {
                        RecognitionGuide(pose, portraitSize, reduced, celebrate, reward)
                    }
                    PromptBubble(false) { Text(item.form, style = style) }
                }
            } else {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    key(slot.ordinal) {
                        RecognitionGuide(pose, portraitSize, reduced, celebrate, reward)
                    }
                    PromptBubble(true) {
                        Text(item.form, style = style, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
        if (recognition) {
            if (choices != null) {
                if (density.fontScale <= 1.15f && androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 750) {
                    Spacer(Modifier.height(74.dp))
                }
                val result = slot.recognized
                choices.forEach { choice ->
                    val correctChoice = result != null && choice == item.meaning
                    val incorrectChoice = result == false && choice == selectedChoice
                    val chosen = choice == selectedChoice
                    RecognitionTile(choice, chosen, correctChoice, incorrectChoice,
                        result == true && correctChoice, reward, !app.busy && result == null,
                        Modifier.fillMaxWidth().semantics {
                            selected = chosen
                            if (correctChoice) contentDescription = "Correct answer · $choice"
                            if (incorrectChoice) contentDescription = "Your answer · $choice"
                        }) { selection = choiceKey(choice) }
                }
            } else if (slot.recognized != null) {
                LessonAnswerFeedback(slot.recognized, reduced) { Text(item.meaning) }
            } else Text("This question no longer has enough distinct answer choices.")
        } else if (revealed || slot.selfRating != null) {
            AnswerLens(rating?.accent, reward) {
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
                                Modifier.weight(1f), enabled = !app.busy, reducedMotion = reduced,
                                face = ratingStyles.getValue(grade).accent)
                        }
                    }
                }
            } else {
                Text("Your rating · ${slot.selfRating}", color = rating?.accent ?: Color.White,
                    fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
