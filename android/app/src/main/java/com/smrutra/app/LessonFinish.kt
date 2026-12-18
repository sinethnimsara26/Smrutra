package com.smrutra.app

import androidx.compose.animation.core.*
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

private val Gold = Color(0xFFFFCF48)
private val Sky = Color(0xFF54CDFF)
internal data class ResultStat(val label: String, val number: Int, val suffix: String = "")

internal fun recognitionStats(answers: List<Boolean>): List<ResultStat> {
    val hits = answers.count { it }
    var run = 0
    var best = 0
    answers.forEach { run = if (it) run + 1 else 0; best = max(best, run) }
    return listOf(ResultStat("Correct", hits, "/${answers.size}"),
        ResultStat("Accuracy", (100.0 * hits / answers.size.coerceAtLeast(1)).roundToInt(), "%"),
        ResultStat("Best run", best))
}

@Composable
internal fun lessonClock(id: Any, reduced: Boolean, duration: Int): State<Float> {
    val animate = !reduced && android.animation.ValueAnimator.areAnimatorsEnabled()
    var done by rememberSaveable(id) { mutableStateOf(false) }
    val clock = remember(id, animate) { Animatable(if (animate && !done) 0f else duration.toFloat()) }
    LaunchedEffect(clock) {
        done = true
        if (clock.value == 0f) clock.animateTo(duration.toFloat(), tween(duration, easing = LinearEasing))
    }
    return clock.asState()
}

internal fun Modifier.arrive(clock: State<Float>, start: Int, distance: Float = 16f) = graphicsLayer {
    val t = clock.value.progress(start, start + 245)
    alpha = (t * 3f).coerceAtMost(1f)
    translationY = distance.dp.toPx() * (1f - t).pow(3)
    scaleX = 1f - .18f * (1f - t).pow(3) + .055f * clock.value.arc(start + 90, start + 245)
    scaleY = scaleX
}

@Composable
private fun TrophyArt(timer: State<Float>, reduced: Boolean, side: Int, finale: Finale) {

    val breeze = remember(finale) { mutableFloatStateOf(0f) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    val moving = focused && !reduced && android.animation.ValueAnimator.areAnimatorsEnabled() &&
        !androidx.compose.ui.platform.LocalContext.current.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode
    LaunchedEffect(lifecycle, moving, breeze) {
        if (moving) lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            var last = android.os.SystemClock.uptimeMillis()
            while (isActive) {
                delay(40)
                val now = android.os.SystemClock.uptimeMillis()
                breeze.floatValue = (breeze.floatValue + (now-last).coerceAtMost(100)*.00088f) % (4f*PI.toFloat())
                last = now
            }
        }
    }
    val star = remember { Path() }
    val pulse = remember(finale) { mutableFloatStateOf(0f) }
    Box(Modifier.size(side.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val ms = timer.value
            val r = size.minDimension / 2
            val phase = breeze.floatValue
            val drift = sin(phase)
            val shine = center + Offset(.22f*r*drift, .16f*r*cos(phase))
            drawCircle(Brush.radialGradient(listOf(Sky.copy(.21f), Color.Transparent), shine, r), r, shine)
            val ring = r*(.89f+.014f*drift+.04f*pulse.floatValue)
            val pearl = Color.White.copy(.74f)
            val ice = Sky.copy(.12f)
            rotate(36f*drift + 10f*pulse.floatValue,center) {
                val rim = Brush.sweepGradient(listOf(ice,pearl,ice,Gold.copy(.42f),ice,pearl,ice),center)
                drawCircle(rim,ring,alpha=.29f,style=androidx.compose.ui.graphics.drawscope.Stroke(9.dp.toPx()))
                drawArc(rim, -148f, 83f, false, center-Offset(ring,ring),
                    androidx.compose.ui.geometry.Size(2*ring,2*ring),
                    style=androidx.compose.ui.graphics.drawscope.Stroke(2.3.dp.toPx(),cap=StrokeCap.Round))
                drawCircle(rim,ring,style=androidx.compose.ui.graphics.drawscope.Stroke(1.2.dp.toPx()))
                drawCircle(rim,ring-5.dp.toPx(),alpha=.44f,style=androidx.compose.ui.graphics.drawscope.Stroke(.7.dp.toPx()))
            }
            drawCircle(Brush.radialGradient(listOf(Gold.copy(.22f), Color.Transparent),
                center, r), r)
            if (ms < 1500f) repeat(22) { i ->
                val f = ms.progress(80 + i % 4 * 45, 1100 + i % 5 * 100)
                val angle = i * 2.39996f
                val radius = r * (.32f + .78f * (1 - (1-f).pow(3)))
                val point = center + Offset(cos(angle)*radius, sin(angle)*radius + f*f*r*.6f)
                val color = listOf(Gold, Sky, Lime, Color.White)[i%4]
                rotate(f*240 + i*14f, point) {
                    drawRect(color.copy((1-f)*f.coerceAtMost(.15f)/.15f), point,
                        androidx.compose.ui.geometry.Size(5.dp.toPx(), 10.dp.toPx()))
                }
            }
            repeat(6) { i ->
                val beat = pulse.floatValue
                val orbit = if (reduced || finale.seen) 0f else ms.progress(0,1780)
                val twinkle = sin(phase*2f+i*1.7f)
                val angle = .10f*sin(phase+i) + i * 1.0472f - .38f + .42f*(orbit-1f) + beat * (if (i%2==0) .13f else -.10f)
                val point = center + Offset(cos(angle)*r*(.93f+.06f*beat),
                    sin(angle)*r*(.89f+.05f*beat)-r*.04f*beat + r*.042f*twinkle)
                val a = (if (i%2 == 0) 9.dp else 6.dp).toPx() * (1 + .23f*twinkle + .38f*beat + ms.arc(140+i*90,500+i*90))
                val path = star.apply { rewind() }
                repeat(8) { n ->
                    val d = if (n%2 == 0) a else a*.32f
                    val x = point.x + cos(n*.785398f+beat*.52f + drift*.32f)*d
                    val y = point.y + sin(n*.785398f+beat*.52f + drift*.32f)*d
                    if (n == 0) path.moveTo(x,y) else path.lineTo(x,y)
                }
                path.close()
                drawPath(path, if (i%2 == 0) Gold else Color.White)
            }
        }
        Box(Modifier.arrive(timer, 0, 42f).size((side*.94f).dp).graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0f to Color.Black, .86f to Color.Black, 1f to Color.Transparent),
                blendMode = BlendMode.DstIn)
        }, contentAlignment = Alignment.BottomCenter) {
            val size = (side*.93f).toInt()
            Portrait(finale.look, "ready", size, reduced, finish = finale.style, pulse = pulse, settled = finale.seen, breeze = breeze)
        }
    }
}

@Composable
private fun StatCard(stat: ResultStat, index: Int, timer: State<Float>, modifier: Modifier, stacked: Boolean) {
    val accent = ratingStyles[stat.label]?.accent ?: listOf(Gold, Lime, Sky)[index % 3]
    val start = 620 + index * 180
    val number by remember(stat, timer) { derivedStateOf {
        (stat.number * timer.value.progress(start, start + 330)).roundToInt()
    } }
    val cell = modifier.arrive(timer, start, 26f)
        .clearAndSetSemantics { contentDescription = "${stat.label} ${stat.number}${stat.suffix}" }
        .padding(horizontal = 2.dp)
    if (stacked) {
        Row(cell.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(stat.label, Modifier.weight(1f), color = Color(0xFFE4EFF7),
                fontFamily = MascotDisplayFont, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("$number${stat.suffix}", color = accent, fontFamily = WordmarkFont,
                fontWeight = FontWeight.Bold, fontSize = 28.sp)
        }
        return
    }
    Column(cell.padding(vertical = 21.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$number${stat.suffix}", color = accent, fontFamily = WordmarkFont,
            fontWeight = FontWeight.Bold, letterSpacing = .3.sp, fontSize = 36.sp,
            lineHeight = 40.sp, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"), textAlign = TextAlign.Center)
        Text(stat.label, color = Color(0xFFE4EFF7), fontFamily = MascotDisplayFont,
            fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, lineHeight = 21.sp,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
internal fun LessonFinish(id: String, title: String, message: String, stats: List<ResultStat>,
                          reduced: Boolean, enabled: Boolean, action: String, leave: () -> Unit,
                          finale: Finale) {
    val timer = lessonClock(id, reduced || finale.seen, 1780)
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val viewport = with(LocalDensity.current) {
        Offset(config.screenWidthDp.dp.toPx(), config.screenHeightDp.dp.toPx())
    }
    val light = { timer.value.progress(410, 1650) }
    BoxWithConstraints(Modifier.fillMaxSize().finishLight(0, viewport, light)) {
        val wideText = LocalDensity.current.fontScale > 1.2f || maxWidth < 340.dp
        val side = if (wideText) minOf(maxWidth * .64f, maxHeight * .30f).value.toInt()
            else minOf(maxWidth * .79f, maxHeight * .39f, 350.dp).value.toInt()
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Spacer(Modifier.weight(1f))
                TrophyArt(timer, reduced, side, finale)
                Text(title, Modifier.arrive(timer, 185).semantics { heading() },
                    color = Gold, fontFamily = MascotDisplayFont, fontSize = 31.sp, lineHeight = 38.sp,
                    letterSpacing = (-.45).sp, fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center)
                Text(message, Modifier.arrive(timer, 380).padding(vertical = 12.dp),
                    color = Color(0xFFE1EBF3), style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center)
                Spacer(Modifier.height(if (wideText) 6.dp else 16.dp))
                val columns = if (wideText) 1 else if (stats.size == 4) 2 else 3
                Column(Modifier.fillMaxWidth().arrive(timer, 490).clip(RoundedCornerShape(28.dp))
                    .finishLight(1, viewport, light).padding(horizontal = 5.dp, vertical = 5.dp)) {
                    stats.chunked(columns).forEachIndexed { row, entries ->
                        if (row > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Color.White.copy(.18f))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            entries.forEachIndexed { i, stat ->
                                if (i > 0) Spacer(Modifier.width(1.dp).height(66.dp)
                                    .background(Brush.verticalGradient(listOf(Color.Transparent,
                                        Color.White.copy(.5f), Color.Transparent))))
                                StatCard(stat, row * columns + i, timer, Modifier.weight(1f), wideText)
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
            }
            }
            val shape = RoundedCornerShape(28.dp)
            val touch = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val held by touch.collectIsPressedAsState()
            val press by animateFloatAsState(if (held) .96f else 1f,
                tween(if (reduced) 0 else 95), label = "Finish press")
            Box(Modifier.padding(top = 14.dp).fillMaxWidth().graphicsLayer { scaleX = press; scaleY = press }.clip(shape)
                .finishLight(2, viewport, light) { (1f - press) * 25f }
                .clickable(touch, null, enabled = enabled, role = Role.Button, onClick = leave)
                .heightIn(min = 54.dp).padding(12.dp), contentAlignment = Alignment.Center) {
                Text(action, fontFamily = MascotDisplayFont, fontWeight = FontWeight.ExtraBold,
                    fontSize = 21.sp, color = Color(0xFF072442), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun QuestionTitle(label: String, id: String, reduced: Boolean) {
    val entry = lessonClock(id, reduced, 360)
    Text(label, Modifier.arrive(entry, 0, 13f).semantics { heading() },
        style = MaterialTheme.typography.headlineMedium, fontFamily = MascotDisplayFont, fontWeight = FontWeight.ExtraBold)
}

@Composable
internal fun QuestionRachel(pose: String, size: Int, reduced: Boolean, correct: Boolean,
                            reward: State<Float>, interlude: State<Float>, variant: Int, active: Boolean, art: VictoryArt) {
    if (active && !reduced && remember(interlude) { derivedStateOf { interlude.value < 1580f } }.value) {
        val grade = listOf("Good", "Easy", "Hard")[variant]
        val art = rememberRatingArt(1L, 0, grade)
        val motion = remember(interlude) { derivedStateOf {
            minOf(interlude.value, 1580f - interlude.value).coerceIn(0f, 680f)
        } }
        Box(Modifier.size(size.dp)) {
            RatingGuide(art, grade, true, motion, size, reduced, pose)
            Canvas(Modifier.fillMaxSize()) { ratingSparks(interlude.value, Gold) }
        }
        return
    }
    RecognitionGuide(pose, size, reduced, correct, reward, art)
}
