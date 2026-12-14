package com.smrutra.app

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException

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
    val art by produceState<Bitmap?>(null, assets, sample, guide.id, preset.id) {
        value = withContext(Dispatchers.IO) { CastCache.load(assets, castPaths(guide.id, preset.id), sample) }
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
internal fun RachelCelebration(app: AppController, id: String, outcome: FeedbackEvent, reducedMotion: Boolean) {
    val finalPose = Expressions.forFeedback(outcome)
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val animate = !reducedMotion && android.animation.ValueAnimator.areAnimatorsEnabled()
    var pose by remember(id) { mutableStateOf(finalPose) }
    LaunchedEffect(id, animate, lifecycle) {
        if (animate && app.beginCelebration(id)) {
            try {
                lifecycle.currentStateFlow.first { it.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) }
                pose = Expressions.resolve("neutral")
                delay(115)
                if (lifecycle.currentState != androidx.lifecycle.Lifecycle.State.RESUMED) return@LaunchedEffect
                pose = Expressions.resolve("celebrate")
                delay(315)
            } finally {
                pose = finalPose
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CastPortrait(guides.first(), pose, !animate, size = 82)
        Text(when (outcome) {
            FeedbackEvent.Assisted -> "You found the word with support."
            FeedbackEvent.Complete -> "Nice work making time to practice!"
            else -> "You recalled it without a clue."
        }, style = MaterialTheme.typography.bodyMedium)
    }
}
