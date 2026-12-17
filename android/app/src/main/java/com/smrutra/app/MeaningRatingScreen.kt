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
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color

private fun choiceKey(choice: String): String = UUID.nameUUIDFromBytes(choice.toByteArray()).toString()

internal data class RatingStyle(val accent: Color, val cheer: String)
internal val ratingStyles = linkedMapOf(
    "Again" to RatingStyle(Color(0xFFFF898D), "Let’s revisit it"),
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
    val sheets = remember(plan.plan.id, reduced) { VictorySheets() }
    if (slot == null) {
        val replay = plan.plan.activity.startsWith("Replay")
        val stats = if (recognition) recognitionStats(plan.slots.map { it.recognized == true })
            else grades.map { grade -> ResultStat(grade, plan.slots.count { it.selfRating == grade }) }
        val message = when {
            !recognition -> "${plan.resolved} meanings rated"
            plan.slots.all { it.recognized == true } -> "Perfect! You got all ${plan.resolved} right."
            else -> "${plan.resolved} meanings practiced"
        }
        LessonFinish(plan.plan.id, if (replay) "Review complete!" else "Lesson complete!",
            message, stats, reduced, !app.busy, "Continue", close, sheets)
        return
    }
    val questionId = "${plan.plan.id}:$ordinal"
    val halfway = plan.resolved > 0 && plan.resolved == plan.plan.plannedTotal / 2
    val cameo = recognition && halfway && !slot.resolved && selection == null
    val entry = lessonClock(questionId, reduced || !cameo, 1580)
    val variant = rememberSaveable(questionId) { kotlin.random.Random.nextInt(3) }
    val frames = if (!recognition) rememberRatingArt(plan.plan.day, ordinal) else emptyMap()
    val rating = slot.selfRating?.let(ratingStyles::get)
    val celebrate = slot.recognized == true || rating != null
    val reward = key(plan.plan.id, ordinal) {
        val unanswered = remember { !slot.resolved }
        responsePhase(unanswered && celebrate && !reduced)
    }
    val pose = when {
        slot.recognized == true -> "correct"
        slot.recognized == false -> "try_again"
        recognition && selection != null -> "hint"
        else -> when (slot.selfRating) {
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
        onClose = close, questionKey = questionId,
        footer = footerLabel?.let { label ->
            {
                val result = slot.recognized
                if (label == "Continue" && rating != null) {
                    LessonResponseDock(true, reduced, rating.cheer, null, !app.busy, continueLesson,
                        rewardClock = reward, ratingAccent = rating.accent, selfRating = slot.selfRating)
                } else if (label == "Continue" && result != null) {
                    androidx.compose.runtime.key(slot.ordinal) {
                        LessonResponseDock(result, reduced, if (result) listOf("Nicely done!", "You got it!", "Excellent!")[slot.ordinal % 3] else "Not quite",
                            if (result) null else item?.meaning, !app.busy, continueLesson, rewardClock = reward)
                    }
                } else {
                    val ready = label != "Check answer" || selectedChoice != null
                    LessonAction(label, onClick = {
                        when (label) {
                            "Continue" -> continueLesson()
                            "Check answer" -> if (selectedChoice != null)
                                app.recognizeMeaning(slot, selectedChoice)
                            "Show answer" -> { revealed = true; item?.let { app.voice.speak(it, "meaning", "example") } }
                        }
                    }, modifier = Modifier.fillMaxWidth(),
                        enabled = !app.busy && ready, ready = ready)
                }
            }
        }) {
        if (item == null) {
            Text("This question has changed since the activity was planned.")
            return@LessonShell
        }
        // The launch popup can hold window focus for the first few frames.
        val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
        androidx.compose.runtime.LaunchedEffect(questionId, focused) {
            if (focused && app.autoWord && !slot.resolved && !revealed) {
                androidx.compose.runtime.withFrameNanos { }
                app.autoWord = false
                app.voice.speak(item, "target")
            }
        }
        QuestionTitle(if (recognition) "Choose the meaning" else "Recall the meaning", questionId, reduced)
        val density = androidx.compose.ui.platform.LocalDensity.current
        val portraitSize = when {
            density.fontScale >= 1.6f -> 72
            density.fontScale > 1.25f -> 104
            !recognition && revealed && item.language == "en" && app.voice.clips.isNotEmpty() -> 116
            else -> 166
        }
        val victory = if (recognition) rememberVictoryArt(portraitSize, reduced, sheets = sheets) else null
        val word = item.form.displayWord()
        val style = MaterialTheme.typography.headlineMedium.copy(fontFamily = ReadingFont, fontWeight = FontWeight.Bold)
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val available = with(density) { (maxWidth - portraitSize.dp - 42.dp).roundToPx() }
            val naturalWidth = measurer.measure(word, style, softWrap = false).size.width
            if (naturalWidth <= available) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    key(slot.ordinal) {
                        if (recognition) QuestionRachel(pose, portraitSize, reduced, celebrate, reward, entry, variant, cameo, requireNotNull(victory))
                        else RatingGuide(frames, slot.selfRating, revealed, reward, portraitSize, reduced, pose)
                    }
                    PromptBubble(false) { Text(word, style = style) }
                }
            } else {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    key(slot.ordinal) {
                        if (recognition) QuestionRachel(pose, portraitSize, reduced, celebrate, reward, entry, variant, cameo, requireNotNull(victory))
                        else RatingGuide(frames, slot.selfRating, revealed, reward, portraitSize, reduced, pose)
                    }
                    PromptBubble(true) {
                        Text(word, style = style, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
        if (recognition || !revealed && slot.selfRating == null)
            VoiceControls(app, item, slot.recognized != null, meaning = true)
        if (recognition) {
            if (choices != null) {
                val height = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
                if (density.fontScale <= 1.15f && height >= 750 && (slot.recognized == null || item.language != "en" || app.voice.clips.isEmpty())) {
                    Box(Modifier.fillMaxWidth().height(if (cameo) 38.dp else 22.dp), contentAlignment = Alignment.Center) {
                        if (cameo) Text(listOf("Halfway there!", "Keep it up!", "You’ve got this!")[variant],
                            modifier = Modifier.arrive(entry, 90), color = Color(0xFFFFCF48),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                    }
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
                        }) { selection = choiceKey(choice); if (item.language == "en" && app.voice.clips.isNotEmpty() && !app.voice.playing) app.feedback.send(null, FeedbackEvent.Next) }
                }
            } else if (slot.recognized != null) {
                LessonAnswerFeedback(slot.recognized, reduced) { Text(item.meaning) }
            } else Text("This question no longer has enough distinct answer choices.")
        } else if (revealed || slot.selfRating != null) {
            AnswerLens(rating?.accent, reward) {
                Text(item.meaning, style = MaterialTheme.typography.titleLarge)
                VoiceControls(app, item, true, meaning = true)
                val examples = org.json.JSONArray(item.examples)
                if (examples.length() > 0) Text(examples.getString(0))
                if (rating != null && slot.selfRating != null) {
                    Spacer(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(.19f)))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("YOUR RATING", fontSize = 15.sp, letterSpacing = 1.6.sp,
                                fontWeight = FontWeight.Bold, color = Color(0xFFD5E5F0))
                            Text(slot.selfRating, fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.headlineMedium, color = rating.accent)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.Bottom) {
                            repeat(4) { i ->
                                val filled = i <= grades.indexOf(slot.selfRating)
                                val height = if (filled) 12 + 6 * i else 7
                                Box(Modifier.width(12.dp).height(height.dp)
                                    .background(if (filled) rating.accent else Color.White.copy(.24f),
                                        RoundedCornerShape(6.dp)))
                            }
                        }
                    }
                }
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
            }
        }
    }
}
