package com.smrutra.app

import kotlinx.coroutines.flow.first
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipPath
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
import androidx.compose.ui.graphics.asComposeRenderEffect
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

internal object CastCache {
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
    if (guide.id == "recall" && look != null) {
        Portrait(look, when (preset.face) {
            Expression.Happy -> "good"
            Expression.Encouraging -> "again"
            Expression.Ready -> if (preset.id == "hint") "ready" else "think"
        }, size, reducedMotion, placement)
        return "Rachel"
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
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
            val bitmap = frame
            if (bitmap != null) {
                Image(remember(bitmap) { bitmap.asImageBitmap() }, null, Modifier.size(86.dp).graphicsLayer {
                    val bounce = if (animate) lift.value else 0f
                    translationY = -6.dp.toPx() * bounce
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

// Both atlases are decoded at source size for every presentation. Their owner
// follows a single lesson, while the sampled bridges belong to one layout.
internal class VictorySheets {
    var jump by mutableStateOf<Bitmap?>(null)
    var rest by mutableStateOf<Bitmap?>(null)
}

internal class VictoryArt(val oneShot: Boolean = false, restored: Boolean = false,
                          private val sheets: VictorySheets = VictorySheets()) {
    var settled by mutableStateOf(restored)
        private set

    // Never recycle a bitmap still referenced by a RenderThread display list.
    fun finish() {
        if (!oneShot || rest == null || settled) return
        settled = true
        bridges.clear()
        sheet = null
    }

    var sheet: Bitmap?
        get() = sheets.jump
        set(value) { sheets.jump = value }
    var rest: Bitmap?
        get() = sheets.rest
        set(value) { sheets.rest = value }
    val bridges = androidx.compose.runtime.mutableStateMapOf<Int, androidx.compose.ui.graphics.ImageBitmap>()
}

// Keep animation assets at lesson scope across question changes. Do not retain
// the small and large bridge sets together after entering the finish screen.
@Composable
internal fun rememberVictoryArt(size: Int, reduced: Boolean,
                                finishClock: androidx.compose.runtime.State<Float>? = null,
                                sheets: VictorySheets? = null): VictoryArt {
    val assets = LocalContext.current.assets
    val sample = if (size > 185) 1 else 2
    val animate = !reduced && android.animation.ValueAnimator.areAnimatorsEnabled()
    val art = remember(assets, sample, animate, finishClock, sheets) {
        VictoryArt(oneShot = finishClock != null, restored = finishClock != null && finishClock.value >= REWARD_END_MS,
            sheets = sheets ?: VictorySheets())
    }
    LaunchedEffect(art, art.settled) {
        if (!animate) return@LaunchedEffect
        suspend fun read(path: String, scale: Int = 1) = withContext(Dispatchers.IO) {
            if (scale == 1) {
                try { assets.decodeDisplayBitmap(path) } catch (_: IOException) { null }
            } else assets.open(path).use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = scale })
            }
        }
        if (art.settled) {
            if (art.rest == null) art.rest = read("cast/motion/settle.webp")
            return@LaunchedEffect
        }
        if (art.sheet == null) art.sheet = read("cast/motion/victory.webp")
        for (index in (0..4) + (6..13)) {
            val frame = try { read("cast/bridges/v$index.webp", sample) }
                catch (_: IOException) { null }
            if (frame != null) art.bridges[index] = frame.asImageBitmap()
        }
        if (art.rest == null) art.rest = read("cast/motion/settle.webp")
    }
    return art
}

@Composable
internal fun RecognitionGuide(pose: String, size: Int, reduced: Boolean, correct: Boolean,
                              clock: androidx.compose.runtime.State<Float>,
                              frames: VictoryArt = rememberVictoryArt(size, reduced, clock)) {
    val bitmap = if (frames.settled) frames.rest else frames.sheet
    val bridges = frames.bridges
    val animate = !reduced && android.animation.ValueAnimator.areAnimatorsEnabled()
    if (bitmap == null || !correct || !animate) {
        CastPortrait(guides.first(), Expressions.authored(pose), reduced, size)
        return
    }
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val portrait = frames.rest
    val idle = remember(portrait) { portrait?.asImageBitmap() }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    // A restored answer skips the cheer. Once settled, only eyelids can change.
    var tail by remember(clock) {
        mutableStateOf(if (clock.value >= REWARD_END_MS) SETTLED_MS else REWARD_END_MS)
    }
    if (frames.oneShot && !frames.settled) {
        LaunchedEffect(frames, clock) {
            androidx.compose.runtime.snapshotFlow { tail == SETTLED_MS && frames.rest != null }.first { it }
            frames.finish()
        }
    }
    var lid by remember(clock) { mutableStateOf(0f) }
    LaunchedEffect(clock, lifecycle) {
        androidx.compose.runtime.snapshotFlow { clock.value }.first { it >= REWARD_END_MS }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                if (tail < SETTLED_MS) {
                    delay(1170)
                    androidx.compose.animation.core.animate(1850f, SETTLED_MS.toFloat(),
                        animationSpec = androidx.compose.animation.core.tween(SETTLED_MS - 1850,
                            easing = androidx.compose.animation.core.LinearEasing)) { value, _ -> tail = value.toInt() }
                }
                delay(1260)
                var pause = 3100L
                while (true) {
                    lid = .53f
                    delay(42)
                    lid = 1f
                    delay(78)
                    lid = .48f
                    delay(44)
                    lid = 0f
                    delay(pause)
                    pause = if (pause == 3100L) 4270L else 3100L
                }
            } finally {
                lid = 0f
                tail = SETTLED_MS
            }
        }
    }
    androidx.compose.foundation.Canvas(Modifier.size(size.dp)) {
        val ms = maxOf(clock.value, if (tail > REWARD_END_MS) tail.toFloat() else 0f)
        val cel = victoryCel(ms)
        val target = androidx.compose.ui.unit.IntSize(this.size.width.toInt(), this.size.height.toInt())
        val bridge = bridges[cel]
        val step = victoryStep(cel, ms)
        val lift = 12f * ms.arc(SECOND_NOTE_MS, 415) + 3.5f * ms.arc(415, 650)
        if (bridge != null && step in 0..6) {
            val edge = bridge.height
            drawImage(bridge, androidx.compose.ui.unit.IntOffset(step * edge, 0),
                androidx.compose.ui.unit.IntSize(edge, edge),
                androidx.compose.ui.unit.IntOffset(0, -lift.dp.roundToPx()), target)
        } else if (cel >= FIRST_RETURN && idle != null) {
            val frame = cel - FIRST_RETURN
            drawImage(idle, androidx.compose.ui.unit.IntOffset(frame % 3 * 288, frame / 3 * 288),
                androidx.compose.ui.unit.IntSize(288, 288), dstSize = target)
            if (cel == IDLE_CEL && lid > 0f) scale(this.size.width / 288f, this.size.height / 288f, Offset.Zero) {
                drawRestingLids(lid)
            }
        } else {
            val frame = if (cel >= FIRST_RETURN) 0 else cel
            drawImage(image, androidx.compose.ui.unit.IntOffset(frame % 3 * 288, frame / 3 * 288),
                androidx.compose.ui.unit.IntSize(288, 288), androidx.compose.ui.unit.IntOffset(0, -lift.dp.roundToPx()), target)
        }
    }
}

internal const val FIRST_RETURN = 6
internal const val IDLE_CEL = FIRST_RETURN + 8
internal const val SETTLED_MS = 2690
// Accelerate the lowering arm, then ease into the hand-on-heart pose.
private val settleMarks = intArrayOf(2070, 2170, 2250, 2310, 2360, 2410, 2470, 2560, SETTLED_MS)

private val jumpMarks = intArrayOf(0, 65, SECOND_NOTE_MS, 204, 390, 2070)
internal fun victoryStep(cel: Int, ms: Float): Int {
    if (cel == IDLE_CEL) return -1
    val marks = if (cel < FIRST_RETURN) jumpMarks else settleMarks
    val index = if (cel < FIRST_RETURN) cel else cel - FIRST_RETURN
    val start = if (cel == 4) 1850 else marks[index]
    return (ms.progress(start, marks[index + 1]) * 8).toInt() - 1
}

internal fun victoryCel(ms: Float): Int = when {
    ms < 65 -> 0
    ms < SECOND_NOTE_MS -> 1
    ms < 204 -> 2
    ms < 390 -> 3
    ms < settleMarks.first() -> 4
    else -> FIRST_RETURN + settleMarks.indexOfLast { it <= ms }
}

// Lash lines are registered to the final 288 x 288 cel. Keep both lids inside
// their eye contours, leaving the hair, eyebrows and face completely stationary.
private fun DrawScope.drawRestingLids(closed: Float) {
    fun lid(x: Float, y: Float, mask: Path) {
        val crease = y - 19f + 27f * closed
        clipPath(mask) {
            if (closed == 1f) drawPath(mask, Color(0xFFFAC2A5))
            else drawPath(Path().apply {
                moveTo(x - 5f, y + 2f)
                lineTo(x - 5f, y - 22f)
                lineTo(x + 26f, y - 22f)
                lineTo(x + 26f, y - 5f)
                quadraticTo(x + 11f, crease, x - 5f, y + 2f)
                close()
            }, Color(0xFFFAC2A5))
        }
        drawPath(Path().apply {
            moveTo(x, y)
            quadraticTo(x + 12f, crease, x + 21f, y - 8f)
            quadraticTo(x + 12f, crease + 4f, x, y)
        }, Color(0xFF361921))
    }
    lid(114f, 89f, Path().apply {
        moveTo(111f, 91f)
        cubicTo(117f, 79f, 129f, 70f, 136f, 82f)
        cubicTo(139f, 94f, 119f, 98f, 111f, 91f)
    })
    lid(151f, 72f, Path().apply {
        moveTo(150f, 71f)
        cubicTo(152f, 62f, 165f, 60f, 174f, 64f)
        cubicTo(172f, 80f, 154f, 86f, 150f, 71f)
    })
}

internal val ratingLooks = listOf("cobalt", "v-neck", "coral", "beach", "crop")
internal val ratingPoses = listOf("think", "ready", "again", "hard", "good", "easy")

// Hold the outfit across reveal, response and process recreation. Decode off the UI thread.
// The halfway cameo has a known reaction, unlike an unanswered rating.
internal fun ratingAssets(grade: String?): Pair<List<String>, List<String>> = when (grade) {
    "Good" -> listOf("ready", "good") to listOf("good")
    "Hard" -> listOf("ready", "think", "hard") to listOf("hard")
    "Easy" -> listOf("ready", "hard", "easy") to listOf("easy")
    else -> ratingPoses to ratingPoses.filter { it != "ready" }
}

@Composable
internal fun rememberRatingArt(day: Long, ordinal: Int, cameo: String? = null): Map<String, Bitmap> {
    val assets = LocalContext.current.assets
    val look = ratingLooks[Math.floorMod(day + ordinal, ratingLooks.size.toLong()).toInt()]
    return androidx.compose.runtime.key(look, cameo) {
        val frames by produceState<Map<String, Bitmap>>(emptyMap(), assets, look) {
            value = withContext(Dispatchers.IO) {
                val (poses, transitions) = ratingAssets(cameo)
                poses.mapNotNull { pose ->
                    CastCache.load(assets, listOf("cast/ratings/$look-$pose.webp"), 1)?.let { pose to it }
                }.toMap() + transitions.mapNotNull { pose ->
                    CastCache.load(assets, listOf("cast/bridges/$look-$pose.webp"), 1)?.let { "to-$pose" to it }
                }.toMap()
            }
        }
        frames
    }
}

@Composable
internal fun RatingGuide(frames: Map<String, Bitmap>, rating: String?, revealed: Boolean,
                         clock: androidx.compose.runtime.State<Float>, size: Int, reduced: Boolean, fallback: String) {
    // Pose and strip selection are finished by 240 ms. Only the transform
    // continues afterwards. The reverse pass uses the same clock and frames.
    val ms by remember(clock) {
        androidx.compose.runtime.derivedStateOf { clock.value.coerceAtMost(240f) }
    }
    val pose = when (rating) {
        "Again" -> if (ms < 110f) "ready" else "again"
        "Hard" -> if (ms < 135f) "think" else "hard"
        "Good" -> if (ms < 95f) "ready" else "good"
        "Easy" -> if (ms < 108f) "hard" else "easy"
        else -> if (revealed) "ready" else "think"
    }
    val revealClock = lessonClock(revealed, reduced || !revealed || rating != null, 240)
    val edge = rating?.lowercase(java.util.Locale.ROOT) ?: "think"
    val transition = if (rating == null) revealClock.value else ms
    val strip = frames["to-$edge"]
    val step = (transition.progress(0, 240) * 8).toInt() - 1
    val bitmap = frames[if (rating != null && ms < 30) "ready" else pose]
    if (bitmap == null) {
        CastPortrait(guides.first(), Expressions.authored(fallback), reduced, size)
        return
    }
    val display = if (strip != null && step in 0..6 && (rating != null || revealed)) strip else bitmap
    val image = remember(display) { display.asImageBitmap() }
    androidx.compose.foundation.Canvas(Modifier.size(size.dp).graphicsLayer {
        val ms = clock.value
        when (rating) {
            "Again" -> {
                val nod = ms.arc(50, 615)
                translationY = 5.dp.toPx() * nod
                rotationZ = -4f * nod
            }
            "Hard" -> {
                translationY = 4.dp.toPx() * ms.arc(0, 135) - 7.dp.toPx() * ms.arc(135, 370)
                translationX = 5.dp.toPx() * ms.arc(135, 435)
            }
            "Good" -> {
                rotationZ = 7f * ms.arc(80, 326) - 2f * ms.arc(326, 540)
                scaleX = 1f + .065f * ms.arc(95, 445)
                scaleY = scaleX
            }
            "Easy" -> {
                translationY = 6.dp.toPx() * ms.arc(0, 108) - 17.dp.toPx() * ms.arc(108, 380) -
                    6.dp.toPx() * ms.arc(380, 608)
                rotationZ = -6f * ms.arc(108, 380) + 3f * ms.arc(380, 608)
            }
        }
    }) {
        val x = if (display === strip) step * image.height else 0
        drawImage(image, androidx.compose.ui.unit.IntOffset(x, 0),
            androidx.compose.ui.unit.IntSize(image.height, image.height),
            dstSize = androidx.compose.ui.unit.IntSize(this.size.width.toInt(), this.size.height.toInt()))
    }
}

// Read-only full-resolution pixels can be backed by the GPU directly.
private fun AssetManager.decodeDisplayBitmap(path: String): Bitmap? {
    if (android.os.Build.VERSION.SDK_INT >= 28) {
        val decoder = android.graphics.ImageDecoder.createSource(this, path)
        return android.graphics.ImageDecoder.decodeBitmap(decoder)
    }
    return open(path).use { BitmapFactory.decodeStream(it) }
}

@Composable
internal fun IdleRachel(day: Long, size: Int, reduced: Boolean, allowChair: Boolean = false, inviting: Boolean = false,
                        greeting: Boolean = false, reacting: Boolean = false) {
    val assets = LocalContext.current.assets
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val active = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    val enabled = !reduced && android.animation.ValueAnimator.areAnimatorsEnabled()
    val weekday = java.time.LocalDate.ofEpochDay(day).dayOfWeek.value
    val atlas by produceState<Bitmap?>(null, assets, weekday, enabled) {
        value = null
        if (enabled) value = withContext(Dispatchers.IO) {
            try { assets.decodeDisplayBitmap("cast/idle/$weekday.webp") }
            catch (_: IOException) { null }
        }
    }
    val scout by produceState<Bitmap?>(null, assets, weekday, enabled) {
        value = if (weekday == 1 && enabled) withContext(Dispatchers.IO) {
            try { assets.decodeDisplayBitmap("cast/idle/1/scout.webp") } catch (_: IOException) { null }
        } else null
    }
    val sheet = atlas
    var cheer by remember(day, reacting) { mutableStateOf(reacting) }
    LaunchedEffect(day, reacting) {
        if (reacting) { delay(1300); cheer = false }
    }
    val gate = remember(day) { RestGate(kotlin.random.Random.Default) }
    val uncovered = LocalCoveredFrom.current.isInfinite()
    val idle = sheet != null && enabled && !inviting && !greeting && !cheer
    androidx.compose.animation.Crossfade(idle, Modifier.fillMaxSize(),
        animationSpec = androidx.compose.animation.core.tween(if (enabled) 180 else 0),
        label = "Home gesture") { playing ->
        if (!playing || sheet == null) {
            JourneyRachel(!enabled, size, reacting, day, greeting, inviting)
        } else androidx.compose.runtime.key(sheet) {
            val image = remember(sheet) { sheet.asImageBitmap() }
            val extra = remember(scout) { scout?.asImageBitmap() }
            var cell by remember { androidx.compose.runtime.mutableIntStateOf(0) }
            var strip by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
            var tweenCell by remember { androidx.compose.runtime.mutableIntStateOf(0) }
            LaunchedEffect(lifecycle, active, uncovered, idle, extra, allowChair) {
                if (!active || !idle || !uncovered) return@LaunchedEffect
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    val random = kotlin.random.Random.Default
                    var previous = -1
                    cell = 0
                    strip = null
                    val since = android.os.SystemClock.elapsedRealtime()
                    if (allowChair) android.util.Log.i("Immersion", "home=$since wait=${gate.waitMs}")
                    while (true) {
                        val elapsed = android.os.SystemClock.elapsedRealtime() - maxOf(since,lastInteraction)
                        val sitting = allowChair && gate.start(elapsed)
                        if (allowChair) android.util.Log.i("Immersion","rest=$sitting elapsed=$elapsed wait=${gate.waitMs}")
                        val touched = lastInteraction
                        val cycle = if (sitting) chairCycle(random) + IdleBeat(0,900) else {
                            val beats = idleCycle(random, previous)
                            if (extra == null) beats else beats.take(1) + listOf(30,31,32,31,30,0).map {
                                IdleBeat(it, if (it == 32) 1450 else 590)
                            } + beats.drop(1)
                        }
                        if (!sitting) previous = cycle.last { it.cell in 1..17 }.cell
                        for (beat in cycle) {
                            if (cell != beat.cell) {
                                val edge = idleEdge(cell, beat.cell)
                                val bridge = withContext(Dispatchers.IO) {
                                    try {
                                        assets.decodeDisplayBitmap("cast/idle/$weekday/${edge.first}-${edge.second}.webp")?.asImageBitmap()
                                    } catch (_: IOException) { null }
                                }
                                if (bridge != null) {
                                    val reverse = edge.first != cell
                                    playStrip(if (sitting && touched != lastInteraction) 145 else if (sitting) 620 else 510, reverse) {
                                        tweenCell = it
                                        strip = bridge
                                    }
                                }
                                cell = beat.cell
                                strip = null
                            }
                            if (sitting) android.util.Log.i("Immersion","cell=$cell at=${android.os.SystemClock.elapsedRealtime()-since}")
                            if (sitting) {
                                var left = beat.holdMs
                                while (left > 0 && lastInteraction == touched) {
                                    delay(minOf(left,150L))
                                    left -= 150
                                }
                            } else delay(beat.holdMs)
                            if (!sitting && cell == 0 && allowChair && android.os.SystemClock.elapsedRealtime() - maxOf(since,lastInteraction) >= gate.waitMs && !gate.done) break
                        }
                    }
                }
            }
            val crisp = if (android.os.Build.VERSION.SDK_INT >= 33) remember { idleLineDetail() } else null
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize().graphicsLayer {
                // Keep the sharpened output while the atlas cell is stationary.
                if (crisp != null) compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
            }.graphicsLayer {
                renderEffect = crisp
            }) {
                val width = minOf(this.size.width, this.size.height * 180f / 304f).toInt()
                val height = width * 304 / 180
                val target = androidx.compose.ui.unit.IntSize(width, height)
                val origin = androidx.compose.ui.unit.IntOffset(
                    (this.size.width.toInt() - width) / 2, (this.size.height.toInt() - height) / 2)
                val bridge = strip
                val src = if (bridge == null) androidx.compose.ui.unit.IntOffset(cell % 6 * 180, (cell % 30) / 6 * 304)
                    else androidx.compose.ui.unit.IntOffset(tweenCell * 180, 0)
                drawImage(bridge ?: (if (cell >= 30) extra ?: image else image), srcOffset = src,
                    srcSize = androidx.compose.ui.unit.IntSize(180, 304), dstOffset = origin, dstSize = target)
            }
        }
    }
}

// Recover local contrast after scaling the atlas to the handset. Keep alpha untouched
// and cap the high-pass contribution to avoid bright outlines on hair and hands.
@androidx.annotation.RequiresApi(33)
private fun idleLineDetail(): androidx.compose.ui.graphics.RenderEffect {
    val shader = android.graphics.RuntimeShader("""
        uniform shader portrait;
        half4 main(float2 p) {
            half4 c = portrait.eval(p);
            if (c.a < 0.95) return c;
            float2 dx = float2(1.5,0.0);
            float2 dy = dx.yx;
            half4 mean = (portrait.eval(p+dx) + portrait.eval(p-dx)
                       + portrait.eval(p+dy) + portrait.eval(p-dy)) * 0.25;
            half3 detail = clamp((c.rgb - mean.rgb) * 0.85, -0.09, 0.09);
            return half4(clamp(c.rgb + detail * mean.a * mean.a, 0.0, c.a), c.a);
        }
    """)
    return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "portrait").asComposeRenderEffect()
}
