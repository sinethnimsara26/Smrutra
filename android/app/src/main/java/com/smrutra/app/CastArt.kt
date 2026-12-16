package com.smrutra.app

import kotlinx.coroutines.flow.first
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.withContext
import java.io.IOException

internal val LocalRachelDay = androidx.compose.runtime.staticCompositionLocalOf<Long?> { null }
internal val LocalRachelLook = androidx.compose.runtime.staticCompositionLocalOf<String?> { null }

private fun rachelLessonLookPath(look: String, pose: String): String {
    val gesture = when (pose) {
        "think", "support", "cheer" -> pose
        "laugh", "clap" -> "cheer"
        else -> "plead"
    }
    return "cast/lesson-looks/$look-$gesture.webp"
}

internal fun rachelWardrobePath(epochDay: Long, framing: String, pose: String): String {
    val day = java.time.LocalDate.ofEpochDay(epochDay).dayOfWeek.value
    return "cast/wardrobe/$day/$framing-$pose.webp"
}
internal fun castPaths(guide: String, expression: String): List<String> {
    if (guide !in setOf("context", "recall") || !expression.matches(Regex("[a-z][a-z0-9_.]*"))) return emptyList()
    return listOf(expression, "neutral").distinct().map { "cast/$guide/$it.webp" }
}

private object CastCache {
    private val cache = object : LruCache<String, Bitmap>(2 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    fun load(assets: AssetManager, paths: List<String>, sample: Int): Bitmap? {
        for (path in paths) {
            val key = "$sample/$path"
            cache.get(key)?.let {
                android.util.Log.d("SmrutraCast", "Cache hit $path")
                return it
            }
            val started = android.os.SystemClock.elapsedRealtimeNanos()
            val decoded = try { assets.open(path).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } }
            catch (_: IOException) { null }
            if (decoded != null) {
                cache.put(key, decoded)
                val millis = (android.os.SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0
                android.util.Log.d("SmrutraCast", "Decoded $path, ${decoded.allocationByteCount} bytes in $millis ms")
                return decoded
            }
        }
        return null
    }
}

@Composable
internal fun CastPortrait(
    guide: Guide, preset: ExpressionPreset, reducedMotion: Boolean, size: Int = 72,
    placement: Modifier = Modifier,
): String? = androidx.compose.runtime.key(guide.id) {
    CastPortraitForGuide(guide, preset, reducedMotion, size, placement)
}

@Composable
private fun CastPortraitForGuide(
    guide: Guide, preset: ExpressionPreset, reducedMotion: Boolean, size: Int, placement: Modifier,
): String? {
    val assets = LocalContext.current.assets
    val sample = if (androidx.compose.ui.platform.LocalDensity.current.density <= 2.6f) 2 else 1
    val day = LocalRachelDay.current
    val look = LocalRachelLook.current
    val basePose = when (preset.face) {
        Expression.Happy -> "cheer"
        Expression.Encouraging -> "support"
        Expression.Ready -> "think"
    }
    val wardrobePose = when (preset.id) {
        "gesture.thumbs_up" -> "thumb"
        "gesture.hands_clasped" -> "plead"
        "face.surprised" -> "surprise"
        "gesture.slow_clap" -> "clap"
        "study.reflect" -> "reflect"
        "hint" -> "wink"
        "face.disappointed" -> "pout"
        "face.laughter" -> "laugh"
        "greeting" -> "ready"
        else -> basePose
    }
    val art by produceState<Bitmap?>(null, assets, sample, guide.id, preset.id, day, look) {
        val original = castPaths(guide.id, preset.id)
        val paths = if (guide.id == "recall" && day != null) {
            val requested = rachelWardrobePath(day, "lesson", wardrobePose)
            listOfNotNull(look?.let { rachelLessonLookPath(it, if (preset.id == "hint") "plead" else basePose) }, requested,
                rachelWardrobePath(day, "lesson", basePose)) + original
        } else original
        value = withContext(Dispatchers.IO) { CastCache.load(assets, paths, sample) }
    }
    val bitmap = art
    if (bitmap == null) return null
    val image = androidx.compose.runtime.remember(bitmap) { bitmap.asImageBitmap() }
    val modifier = placement.size(size.dp)
    if (reducedMotion) Image(image, null, modifier)
    else androidx.compose.animation.Crossfade(image, modifier, label = "Guide pose") { frame ->
        Image(frame, null, modifier)
    }
    return if (guide.id == "context") "Jake" else "Rachel"
}

@Composable
internal fun JourneyRachel(reducedMotion: Boolean, fallbackSize: Int, reacting: Boolean = false,
    day: Long? = null, greeting: Boolean = false, inviting: Boolean = false) {
    val assets = LocalContext.current.assets
    val pose = when {
        greeting -> "wave"
        inviting -> "plead"
        reacting -> "cheer"
        else -> "ready"
    }
    val oldPath = if (reacting) "cast/recall/journey.reaction.webp" else "cast/recall/journey.full.webp"
    val art by produceState<Bitmap?>(null, assets, day, pose) {
        val paths = listOfNotNull(day?.let { rachelWardrobePath(it, "path", pose) },
            oldPath, "cast/recall/journey.full.webp")
        value = withContext(Dispatchers.IO) { CastCache.load(assets, paths, 1) }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val bitmap = art
        if (bitmap == null) CastPortrait(guides.first(), Expressions.authored("relationship.teasing"),
            reducedMotion, fallbackSize)
        else {
            val image = remember(bitmap) { bitmap.asImageBitmap() }
            if (reducedMotion) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            else androidx.compose.animation.Crossfade(image, Modifier.fillMaxSize(),
                animationSpec = androidx.compose.animation.core.tween(170), label = "Rachel wardrobe") { frame ->
                Image(frame, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
    }
}
@Composable
internal fun RachelCelebration(
    app: AppController, id: String, outcome: FeedbackEvent, reducedMotion: Boolean, message: String? = null,
) {
    val finalPose = Expressions.forFeedback(outcome)
    val day = LocalRachelDay.current
    val look = LocalRachelLook.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val animate = !reducedMotion && android.animation.ValueAnimator.areAnimatorsEnabled()
    val assets = LocalContext.current.assets
    val sample = if (androidx.compose.ui.platform.LocalDensity.current.density <= 2.6f) 2 else 1
    var frame by remember(id) { mutableStateOf<Bitmap?>(null) }
    val lift = remember(id) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(id, animate, lifecycle, day, look) {
        suspend fun load(pose: String) = withContext(Dispatchers.IO) {
            val wardrobe = when (pose) {
                "neutral" -> "surprise"
                "face.laughter" -> "laugh"
                "celebrate" -> "clap"
                "assisted", "try_again" -> "support"
                else -> "cheer"
            }
            val paths = listOfNotNull(look?.let { rachelLessonLookPath(it, wardrobe) },
                day?.let { rachelWardrobePath(it, "lesson", wardrobe) }) +
                castPaths("recall", pose)
            CastCache.load(assets, paths, sample)
        }
        val settled = load(finalPose.id)
        if (!animate) {
            frame = settled
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!app.beginCelebration(id)) {
                frame = settled
                return@repeatOnLifecycle
            }
            try {
                frame = load("neutral") ?: settled
                val gesture = if (outcome == FeedbackEvent.Missed) settled
                    else load(if (finalPose.id == "celebrate") "face.laughter" else "celebrate")
                delay(100)
                frame = gesture ?: settled
                lift.snapTo(1f)
                lift.animateTo(0f, androidx.compose.animation.core.tween(340))
            } finally {
                frame = settled
            }
        }
    }
    val idle = if (animate) rememberCheerLoop() else null
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
            val bitmap = frame
            if (bitmap != null) {
                Image(remember(bitmap) { bitmap.asImageBitmap() }, null, Modifier.size(86.dp).graphicsLayer {
                    val bounce = if (animate) lift.value else 0f
                    translationY = -6.dp.toPx() * bounce - 2.dp.toPx() * (idle?.value?.let(::cheerBreath) ?: 0f)
                    scaleX = 1f + .06f * bounce
                    scaleY = scaleX
                })
            }
        }
        Text(message ?: when (outcome) {
            FeedbackEvent.Assisted -> "You found the word with support."
            FeedbackEvent.Complete -> "Nice work making time to practice!"
            else -> "You recalled it without a clue."
        }, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

// One decoded sheet for the current recognition lesson. Draw cells directly to avoid
// six allocations, asynchronous pose swaps and translucent double faces.
@Composable
internal fun RecognitionGuide(pose: String, size: Int, reduced: Boolean, correct: Boolean,
                              clock: androidx.compose.runtime.State<Float>) {
    val assets = LocalContext.current.assets
    val sheet by produceState<Bitmap?>(null, assets) {
        value = withContext(Dispatchers.IO) {
            try { assets.open("cast/motion/victory.webp").use { BitmapFactory.decodeStream(it) } }
            catch (_: IOException) { null }
        }
    }
    val bitmap = sheet
    val animate = !reduced && android.animation.ValueAnimator.areAnimatorsEnabled()

    if (bitmap == null || !correct || !animate) {
        CastPortrait(guides.first(), Expressions.authored(pose), reduced, size)
        return
    }
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val follow = rememberCheerLoop(clock)
    androidx.compose.foundation.Canvas(Modifier.size(size.dp)) {
        val ms = clock.value
        val tail = follow.value
        val cel = victoryCel(ms, tail)
        val jump = ms.arc(SECOND_NOTE_MS, 415)
        val bounce = ms.arc(415, 650)
        val lift = 12f * jump + 3.5f * bounce + 2.6f * cheerBreath(tail) +
            5f * tail.arc(840, 1410) + 1.4f * tail.arc(1410, 1730)
        val cell = androidx.compose.ui.unit.IntSize(288, 288)
        drawImage(image, androidx.compose.ui.unit.IntOffset(cel % 3 * 288, cel / 3 * 288),
            cell, androidx.compose.ui.unit.IntOffset(0, -lift.dp.roundToPx()),
            androidx.compose.ui.unit.IntSize(this.size.width.toInt(), this.size.height.toInt()))
    }
}

internal const val CHEER_LOOP_MS = 2400

// The arm lowers through the open-eyed cel before bending. The second pump is
// smaller and returns through the same cels. Both ends share a resting pose.
internal fun victoryCel(ms: Float, tail: Float): Int = when {
    ms < 65 -> 0
    ms < SECOND_NOTE_MS -> 1
    ms < 204 -> 2
    ms < 390 -> 3
    ms < 525 -> 4
    tail < 760 -> 5
    tail < 945 -> 4
    tail < 1240 -> 3
    tail < 1430 -> 4
    else -> 5
}

internal fun cheerBreath(ms: Float): Float =
    (.5 - .5 * kotlin.math.cos(4.0 * Math.PI * ms / CHEER_LOOP_MS)).toFloat()

// Wait for the shared reward to finish. Only the portrait keeps ticking,
// and only while visible. Never re-dispatch the answer or feedback events.
@Composable
private fun rememberCheerLoop(reward: androidx.compose.runtime.State<Float>? = null):
    androidx.compose.runtime.State<Float> {
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val loop = remember(reward) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(loop, lifecycle) {
        if (reward != null) androidx.compose.runtime.snapshotFlow { reward.value }
            .first { it >= REWARD_END_MS }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            loop.animateTo(CHEER_LOOP_MS.toFloat(), androidx.compose.animation.core.infiniteRepeatable(
                animation = androidx.compose.animation.core.tween(CHEER_LOOP_MS,
                    easing = androidx.compose.animation.core.LinearEasing)))
        }
    }
    return loop.asState()
}
