package com.smrutra.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal enum class Expression { Ready, Happy, Encouraging }

internal data class Guide(val id: String, val name: String, val role: String, val voice: String, val asset: Int? = null)

internal val guides = listOf(
    Guide("recall", "Rachel", "Recall guide", "Try the word from memory first."),
    Guide("context", "Kabir", "Context guide", "Read the example and notice how the word fits."),
    Guide("review", "Tara", "Review guide", "Try again when the word comes up for review."),
)

@Composable
internal fun GuideNote(guide: Guide, preset: ExpressionPreset = Expressions.resolve("greeting"), reducedMotion: Boolean = false, message: String = guide.voice) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val ink = MaterialTheme.colorScheme.onPrimary
        val face = MaterialTheme.colorScheme.primary
        val hasArt = CastPortrait(guide, preset, reducedMotion)
        if (hasArt == null) {
            Canvas(Modifier.size(42.dp)) {
                drawCircle(face)
                drawCircle(ink, size.width * .045f, Offset(size.width * .36f, size.height * .40f))
                drawCircle(ink, size.width * .045f, Offset(size.width * .64f, size.height * .40f))
                when (preset.face) {
                    Expression.Ready -> drawLine(ink, Offset(size.width * .37f, size.height * .65f),
                        Offset(size.width * .63f, size.height * .65f), size.width * .035f)
                    Expression.Happy, Expression.Encouraging -> drawArc(ink, if (preset.face == Expression.Happy) 12f else 35f,
                        if (preset.face == Expression.Happy) 156f else 110f, false,
                        Offset(size.width * .34f, size.height * .49f),
                        androidx.compose.ui.geometry.Size(size.width * .32f, size.height * .28f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(size.width * .035f))
                }
                val palm = when (preset.gesture) {
                    Gesture.Rest -> null
                    Gesture.OpenPalm -> .85f to .66f
                    Gesture.Point -> .87f to .40f
                    Gesture.PalmUp -> .83f to .55f
                    Gesture.Nod -> .70f to .83f
                    Gesture.Chin -> .60f to .69f
                    Gesture.Wave -> .82f to .29f
                    Gesture.HandsTogether -> .50f to .86f
                }
                palm?.let { (x, y) ->
                    val hand = Offset(size.width * x, size.height * y)
                    drawLine(ink, Offset(size.width * .65f, size.height * .84f), hand, size.width * .032f)
                    drawCircle(ink, size.width * .045f, hand)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(hasArt ?: guide.name, style = MaterialTheme.typography.labelLarge)
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun ProgressContent(library: Library?, now: Long, course: JourneyCourse, plans: List<PlannedJourney>) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Progress", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        library?.let {
            val day = localDay(now)
            val completed = it.done(day)
            val candidates = androidx.compose.runtime.remember(it, course) { it.recallCandidates(course) }
            DeckSurface(1) {
                Text(course.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${candidates.count { it.availableAt <= now && it.demand == JourneyDemand.Due }} due · " +
                    "${candidates.count { it.demand == JourneyDemand.New }} new · " +
                    "${candidates.count { it.availableAt <= now && it.demand == JourneyDemand.Retry }} to retry")
                Text("Daily workload · Up to ${it.settings.workload(course)} questions per activity")
                val today = plans.filter { plan -> plan.plan.courseId == course.id && plan.plan.day == day }
                if (today.isNotEmpty()) {
                    Text("Today · ${today.sumOf { plan -> plan.resolved }} of ${today.sumOf { plan -> plan.plan.plannedTotal }} questions completed")
                }
                val courseDays = androidx.compose.runtime.remember(it, course) {
                    val ids = it.items.filter { item -> course.includes(item.language) }.mapTo(mutableSetOf(), Item::id)
                    it.activity.filter { event -> org.json.JSONObject(event.payload).optString("item_id") in ids }
                        .mapTo(mutableSetOf()) { event -> event.day }
                }
                Text("${calculateStreak(courseDays, day)}-day review streak")
            }
            DeckSurface(1) {
                Text("Daily practice across all courses", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("$completed of ${it.settings.dailyGoal} senses · ${it.streak(day)}-day streak")
                LinearProgressIndicator(progress = { (completed.toFloat() / it.settings.dailyGoal).coerceAtMost(1f) },
                    modifier = Modifier.fillMaxWidth())
                val retry = it.unscheduledItems().size
                Text("${it.due(now).size} due · ${it.newItems().size} new" + if (retry == 0) "" else " · $retry to retry")
            }
            val counts = rememberActivity(it.activity, day)
            DeckSurface(0) {
                Text("Last seven days", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val max = (counts.maxOfOrNull { entry -> entry.second } ?: 0).coerceAtLeast(1)
                counts.forEach { (date, count) ->
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(date, modifier = Modifier.weight(.32f))
                        LinearProgressIndicator(progress = { count.toFloat() / max }, modifier = Modifier.weight(.52f))
                        Text(count.toString(), modifier = Modifier.weight(.16f))
                    }
                }
            }
            val outcomes = androidx.compose.runtime.remember(it.activity) {
                it.activity.map { event ->
                    val payload = org.json.JSONObject(event.payload)
                    when {
                        !payload.getBoolean("first_answer_correct") || payload.getBoolean("revealed_before_answer") ||
                            payload.optString("rating") == "again" -> 0
                        payload.getBoolean("hint_used") || payload.optString("practice") == "rehearsal" -> 1
                        else -> 2
                    }
                }.groupingBy { outcome -> outcome }.eachCount()
            }
            DeckSurface(2) {
                Text("Review outcomes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${outcomes[2] ?: 0} correct · ${outcomes[1] ?: 0} assisted · ${outcomes[0] ?: 0} missed")
            }
            if (it.decks.isNotEmpty()) Text("Decks", style = MaterialTheme.typography.titleLarge)
            it.decks.forEachIndexed { index, deck ->
                val fresh = it.newItems(deck.id).size
                val due = it.due(now, deck.id).size
                val retry = it.unscheduledItems(deck.id).size
                val total = it.inDeck(deck.id).size
                DeckSurface(index) {
                    Text(deck.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val retryLabel = if (retry == 0) "" else "$retry to retry · "
                    Text("$fresh new · $due due · $retryLabel${total - fresh - due - retry} scheduled · $total total")
                }
            }
            Text("Achievements", style = MaterialTheme.typography.titleLarge)
            it.progression.achievements.forEach { award ->
                Column {
                    Text(award.title, style = MaterialTheme.typography.titleMedium)
                    Text(if (award.earned) "Earned" else "${award.count} / ${award.target}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun rememberActivity(events: List<Event>, day: Long): List<Pair<String, Int>> =
    androidx.compose.runtime.remember(events, day) {
        val dates = java.time.format.DateTimeFormatter.ofPattern("EEE", java.util.Locale.getDefault())
        val byDay = events.groupingBy(Event::day).eachCount()
        (day - 6..day).map { date -> java.time.LocalDate.ofEpochDay(date).format(dates) to (byDay[date] ?: 0) }
    }
