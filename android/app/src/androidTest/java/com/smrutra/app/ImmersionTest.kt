package com.smrutra.app

import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class ImmersionTest {
    @Test fun inspectExpressions() {
        val args = InstrumentationRegistry.getArguments()
        org.junit.Assume.assumeTrue(args.getString("expressions") == "true")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xff132643))) {
                        val side = (maxWidth.value / 4).toInt()
                        Column(Modifier.align(androidx.compose.ui.Alignment.Center)) {
                            ratingLooks.forEach { look ->
                                Row {
                                    listOf("ready","hard","again","think").forEach {
                                        Portrait(look,it,side,true)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            SystemClock.sleep(12000)
        }
    }

    @Test fun restoredLooksAndCompletion() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".audit"))
        val prefs = context.getSharedPreferences("test_wardrobe",0)
        prefs.edit().clear().commit()
        val registry = Wardrobe(prefs,Random(1))
        var previous = -1
        var last = ""
        repeat(12) { batch ->
            val used = mutableSetOf<String>()
            repeat(12) { index ->
                val id = "$batch-$index"
                val look = registry.choose(id,"0")
                assertNotEquals(last,look)
                assertTrue(used.add(look))
                last = look
                assertEquals(look,Wardrobe(prefs).choose(id,"0"))
                val end = Wardrobe(prefs).finish(id)
                assertFalse(end.seen)
                assertEquals(look,end.look)
                assertNotEquals(previous,end.style)
                assertEquals(end.copy(seen=true),Wardrobe(prefs).finish(id))
                previous = end.style
            }
        }
        for (look in looks) for (pose in ratingPoses) {
            context.assets.open(still(look,pose)).use { assertTrue(it.available()>0) }
        }
    }

    // Opt-in synthetic recording fixture, no database events and no test-only app routes.
    @Test fun completionMatrix() {
        val args = InstrumentationRegistry.getArguments()
        org.junit.Assume.assumeTrue(args.getString("matrix") == "true")
        val cases = listOf("cobalt","day4","crop") + looks.filter { it !in setOf("cobalt","day4","crop") }
        val index = mutableIntStateOf(0)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    val i = index.intValue
                    key(i) {
                        val look = args.getString("look") ?: cases[i % cases.size]
                        val variant = (i + i / cases.size) % 3
                        Box(Modifier.fillMaxSize().background(Color(0xff111c37))) {
                            LessonFinish("sample$i","Review complete!","Perfect! You got all 4 right.",
                                recognitionStats(List(4) { true }),
                                false,true,"Continue",{},Finale(look,variant,false))
                        }
                    }
                }
            }
            val count = args.getString("count")?.toInt() ?: 36
            repeat(count) { i ->
                scenario.onActivity { index.intValue = i }
                SystemClock.sleep(args.getString("hold")?.toLong() ?: 4500)
            }
        }
    }
}
