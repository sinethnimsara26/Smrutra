package com.smrutra.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.json.JSONObject

internal fun Library.contextExercise(item: Item): Pair<JSONObject, JSONObject>? {
    val lesson = senseMetadata[item.id]?.optJSONObject("learning") ?: return null
    val exercise = lesson.optJSONArray("exercises")?.objects()?.firstOrNull {
        it.optString("type") in setOf("cloze", "contrast")
    } ?: return null
    return lesson to exercise
}

internal data class AuxiliarySession(
    val item: Item,
    val lesson: JSONObject,
    val exercise: JSONObject,
    val turn: Int = 0,
    val draft: String = "",
    val correct: Boolean? = null,
    val journeySlot: JourneySlot? = null,
) {
    val scene = lesson.optJSONObject("scene")
    val turns = scene?.getJSONArray("turns")
}

@Composable
internal fun AuxiliaryScreen(app: AppController) {
    val session = app.auxiliary ?: return
    val keyboard = LocalSoftwareKeyboardController.current
    val exercise = session.exercise
    val type = exercise.getString("type")
    val cloze = type == "cloze"
    val recall = type == "recall"
    val turns = session.turns
    val turn = turns?.optJSONObject(session.turn)
    val submit: () -> Unit = { keyboard?.hide(); app.checkAuxiliary() }
    val reduced = app.library?.settings?.reducedMotion == true
    val showDialogue = turn != null && session.correct == null
    val speechQuestion = SpokenQuestion(app.auxiliaryKey(session), session.item,
        if (showDialogue) SpokenPhase.Silent else session.safePhase())
    ReportSpeech(app, speechQuestion)
    val action = when {
        app.voice.waiting -> null
        showDialogue -> null
        session.correct == null -> "Check answer"
        session.journeySlot != null -> "Continue"
        else -> null
    }
    LessonShell(if (session.correct == null) 0 else 1, 1, reduced, !app.busy,
        if (session.journeySlot == null) "Back to library" else "Close lesson", app::stopAuxiliary, questionKey = session.item.id,
        footer = action?.let { label ->
            {
                val correct = session.correct
                if (correct != null) {
                    val expected = when {
                        recall -> session.item.form
                        cloze -> exercise.getJSONArray("answers").getString(0)
                        else -> exercise.getJSONArray("choices").getJSONObject(exercise.getInt("correct")).getString("text")
                    }
                    LessonResponseDock(correct, reduced, if (correct) "Correct" else "Not quite",
                        if (correct) null else "Answer · $expected", !app.busy && !app.voice.locked, app::stopAuxiliary)
                } else {
                    GameButton(label, submit, Modifier.fillMaxWidth(),
                        !app.busy && session.draft.isNotBlank(), reduced)
                }
            }
        }) {
        QuestionTitle(if (recall) "Practice recall" else if (cloze) "Fill the blank" else "Compare words", session.item.id, reduced)
        Text("Extra practice · Your review schedule and XP stay the same.")
        if (turn != null && session.correct == null) {
            val speaker = guides.first { it.id == if (turn.getString("character_id") == "lead_male") "context" else "recall" }
            val phrase = turn.getString("text")
            val density = LocalDensity.current
            if (density.fontScale < 1.4f && WindowInsets.ime.getBottom(density) == 0) {
                GuideNote(speaker.copy(name = if (speaker.id == "context") "Jake" else "Rachel"), Expressions.authored(turn.getString("expression")),
                    app.library?.settings?.reducedMotion == true, phrase)
            } else {
                Text(if (speaker.id == "context") "Jake" else "Rachel", style = MaterialTheme.typography.titleMedium)
                Text(phrase, style = MaterialTheme.typography.bodyLarge)
            }
            Button(onClick = { app.nextAuxiliaryTurn(false) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (session.turn + 1 == turns.length()) "Start exercise" else "Next line")
            }
            OutlinedButton(onClick = { app.nextAuxiliaryTurn(true) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Skip scene")
            }
            return@LessonShell
        }
        val prompt = when {
            recall -> session.item.meaning
            cloze -> exercise.getString("before") + "＿＿" + exercise.getString("after")
            else -> exercise.getString("prompt")
        }
        val density = LocalDensity.current
        if (density.fontScale <= 1.25f && WindowInsets.ime.getBottom(density) == 0) {
            Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                val pose = when (session.correct.takeUnless { app.voice.waiting }) {
                    true -> Expressions.forFeedback(FeedbackEvent.Correct)
                    false -> Expressions.forFeedback(FeedbackEvent.Missed)
                    null -> Expressions.resolve("neutral")
                }
                RachelSpeech(app, speechQuestion, reduced) { CastPortrait(guides.first(), pose, reduced, 152) }
            }
        }
        if ((density.fontScale > 1.25f || WindowInsets.ime.getBottom(density) != 0) && app.voice.legal(speechQuestion)) {
            RachelSpeech(app, speechQuestion, reduced) {
                CastPortrait(guides.first(), Expressions.resolve("neutral"), reduced, 64)
            }
        }
        Text(prompt, style = MaterialTheme.typography.titleLarge)
        if ((cloze || recall) && session.correct == null) {
            OutlinedTextField(session.draft, app::editAuxiliary, Modifier.fillMaxWidth(),
                enabled = !app.busy, label = { Text("Your answer") }, singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (session.draft.isNotBlank()) submit() }))
        } else if (!cloze && session.correct == null) {
            exercise.getJSONArray("choices").objects().forEach { choice ->
                OutlinedButton(onClick = { app.editAuxiliary(choice.getString("text")) }, enabled = !app.busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    val text = choice.getString("text")
                    Text(if (text == session.draft) "Selected · $text" else text)
                }
            }
        }
        if (session.correct != null && !app.voice.waiting) {
            if (speechQuestion.phase == SpokenPhase.Answer)
                app.voice.clip(session.item, "example")?.let { Text(it.text) }
            DeckSurface(if (session.correct) 1 else 2) {
                if (!session.correct && session.draft.isNotBlank()) Text("Your answer · " + session.draft)
                if (recall && (session.correct || session.journeySlot == null)) Text("Answer · " + session.item.form.displayWord())
                if (cloze && (session.correct || session.journeySlot == null)) Text("Answer · " + exercise.getJSONArray("answers").getString(0))
                if (!cloze && !recall) exercise.getJSONArray("choices").objects().forEachIndexed { index, choice ->
                    Text((if (index == exercise.getInt("correct")) "Answer · " else "") +
                        choice.getString("text") + " · " + choice.getString("explanation"))
                }
                if (!recall) Text(exercise.getString("explanation"))
                session.scene?.optString("explanation")?.takeIf {
                    it.isNotBlank() && (recall || it != exercise.getString("explanation"))
                }?.let { Text(it) }

            }

        }
    }
}
