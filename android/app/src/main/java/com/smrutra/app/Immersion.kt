package com.smrutra.app

import androidx.lifecycle.repeatOnLifecycle
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.random.Random

internal val looks = ratingLooks + (1..7).map { "day$it" }
internal fun deck(last: String?, rng: Random): List<String> {
    val bag = looks.shuffled(rng)
    return if (bag.first() == last) bag.drop(1) + bag.first() else bag
}
internal data class Finale(val look: String, val style: Int, val seen: Boolean)
internal class Wardrobe(private val prefs: SharedPreferences, private val rng: Random = Random.Default) {
    fun choose(session: String, question: String): String {
        val key = "look/$session/$question"
        prefs.getString(key, null)?.takeIf { it in looks }?.let { return it }
        val bag = prefs.getString("bag", "")!!.split(",").filter { it in looks }
            .ifEmpty { deck(prefs.getString("last", null), rng) }
        val history = prefs.getString("history", "")!!.lines().filter { it.isNotEmpty() } + key
        val edit = prefs.edit()
        history.dropLast(128).forEach { edit.remove(it) }
        val sessions = (prefs.getString("sessions","")!!.lines().filter { it.isNotEmpty() && it != session } + session)
        sessions.dropLast(32).forEach { edit.remove("final/$it").remove("style/$it") }
        edit.putString("history",history.takeLast(128).joinToString("\n"))
            .putString("sessions",sessions.takeLast(32).joinToString("\n"))
            .putString(key,bag.first()).putString("last",bag.first()).putString("final/$session",bag.first())
            .putString("bag",bag.drop(1).joinToString(",")).apply()
        return bag.first()
    }
    fun finish(id: String): Finale {
        val saved = prefs.getInt("style/$id",-1)
        val style = if (saved >= 0) saved else (0..2).filter { it != prefs.getInt("previous",-1) }.random(rng)
        if (saved < 0) prefs.edit().putInt("previous",style).putInt("style/$id",style).apply()
        return Finale(prefs.getString("final/$id",looks.last())!!,style,saved >= 0)
    }
}

internal fun still(look: String, pose: String): String {
    if (!look.startsWith("day")) return "cast/ratings/$look-$pose.webp"
    val name = when(pose) {
        "again" -> "reflect"
        "hard" -> "support"
        "good" -> "thumb"
        "easy" -> "laugh"
        else -> pose
    }
    return "cast/wardrobe/${look.last()}/lesson-$name.webp"
}

internal suspend fun playStrip(ms: Int, reverse: Boolean, count: Int = 15, show: (Int) -> Unit) {
    val start = withFrameNanos { it }
    var step = 0
    while (step < count) {
        show(if (reverse) count-1-step else step)
        step = withFrameNanos { ((it-start)*count / (ms*1000000L)).toInt() }
    }
}

@Composable
internal fun Portrait(look: String, pose: String, size: Int, reduced: Boolean,
                      modifier: Modifier = Modifier, finish: Int? = null,
                      pulse: MutableFloatState? = null, settled: Boolean = false, breeze: State<Float>? = null) {
    val assets = LocalContext.current.assets
    val target by rememberUpdatedState(pose)
    val animate = !reduced && android.animation.ValueAnimator.areAnimatorsEnabled()
    val active = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    key(look, animate, finish) {
        var image by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
        val hair = remember(look,finish) { if (finish != null && animate) HairMesh(look.startsWith("day")) else null }
        var expressionPose by remember { mutableStateOf(pose) }
        var amount by remember { mutableFloatStateOf(1f) }
        var resting by remember { mutableStateOf(false) }
        val eyes = remember(look) { eyesFor(look) }
        var eyelids by remember { mutableFloatStateOf(0f) }
        var frame by remember { mutableIntStateOf(0) }
        val opacity = remember { androidx.compose.animation.core.Animatable(if (animate) 0f else 1f) }
        var played by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(active) {
            active.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                suspend fun load(path: String) = withContext(Dispatchers.IO) {
                    CastCache.load(assets,listOf(path),1)?.asImageBitmap()
                }
                resting = false
                eyelids = 0f
                pulse?.floatValue = 0f
                val perform = finish != null && animate && !settled && !played
                played = true
                var current = if (perform) "ready" else target
                image = load(still(look,current))
                expressionPose = current
                amount = 1f
                if (opacity.value < 1f) launch { opacity.animateTo(1f, androidx.compose.animation.core.tween(150)) }
                frame = 0
                var returning: androidx.compose.ui.graphics.ImageBitmap? = null
                suspend fun move(next: String) {
                    if (next == current) return
                    android.util.Log.d("Immersion","$look $current>$next finish=$finish")
                    val end = async { load(still(look,next)) }
                    if (animate) {
                        val edge = if (current == "ready") next else current
                        val strip = returning ?: load("cast/bridges/$look-$edge.webp")
                        returning = if (finish != null && next != "ready") strip else null
                        val count = strip?.let { it.width / it.height } ?: 15
                        if (strip != null) playStrip(if (finish == null) 475 else if (next == "ready") 625 else 560,
                            (current == "ready") == (edge == "think"), count) {
                                image = strip
                                expressionPose = edge
                                amount = if (edge == "think") 1f-(it+1f)/(count+1) else (it+1f)/(count+1)
                                frame = it
                                pulse?.floatValue = kotlin.math.sin(Math.PI * it / (count-1)).toFloat()
                            }
                    }
                    pulse?.floatValue = 0f
                    image = end.await()
                    expressionPose = next
                    amount = 1f
                    frame = 0
                    current = next
                }
                if (perform) {
                    val first = listOf("easy","good","again")[finish]
                    move(first)
                    delay(290)
                    move("ready")
                    move(if (finish == 0) "good" else "easy")
                    delay(620)
                    move("ready")
                }
                if (finish != null && animate) {
                    resting = true
                    delay(690)
                    while (isActive) {
                        val start = withFrameNanos { it }
                        do {
                            val t = withFrameNanos { (it-start)/1_000_000f }
                            eyelids = minOf(t/68f, (225f-t)/102f).coerceIn(0f,1f)
                            pulse?.floatValue = eyelids*.26f
                        } while (t < 225f)
                        delay(Random.nextLong(2900,5500))
                    }
                } else snapshotFlow { target }.collect {
                    if (it != current && current != "ready" && it != "ready" && animate) move("ready")
                    move(target)
                }
            }
        }
        Canvas(modifier.size(size.dp).graphicsLayer { alpha = opacity.value }) {
            val img = image ?: return@Canvas
            val side = img.height
            if (resting && hair != null && breeze != null) {
                val phase = breeze.value
                drawIntoCanvas { hair.draw(it.nativeCanvas,img.asAndroidBitmap(),this.size.width,phase) }
            } else drawImage(img,srcOffset=IntOffset(frame*side,0),srcSize=IntSize(side,side),
                dstSize=IntSize(this.size.width.toInt(),this.size.height.toInt()),
                filterQuality=androidx.compose.ui.graphics.FilterQuality.Medium)
            expression(look,expressionPose,amount)
            blink(eyes,look.startsWith("day"),eyelids)
        }
    }
}
