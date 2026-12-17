package com.smrutra.app

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/** Run only with -e voiceJourney true on the disposable audit installation. */
class VoiceJourneyTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private lateinit var app: AppController
    private val events = CopyOnWriteArrayList<String>()
    private val stamp get() = SystemClock.elapsedRealtime()

    private fun main(block: () -> Unit) = inst.runOnMainSync(block)
    private fun waitFor(label: String, condition: () -> Boolean) {
        val end = stamp + 15000
        while (stamp < end) {
            var ok = false
            main { ok = condition() }
            if (ok) return
            SystemClock.sleep(45)
        }
        error("Timed out $label, $events")
    }

    private fun node(n: AccessibilityNodeInfo?, label: String): AccessibilityNodeInfo? {
        n ?: return null
        if (n.text?.toString() == label || n.contentDescription?.toString() == label) return n
        for (i in 0 until n.childCount) node(n.getChild(i), label)?.let { return it }
        return null
    }
    private fun click(label: String) {
        if (label == "Show answer" || label == "Continue") {
            val point = android.graphics.Point()
            @Suppress("DEPRECATION")
            ctx.getSystemService(android.view.WindowManager::class.java).defaultDisplay.getRealSize(point)
            check(point.x == 720 && point.y == 1610)
            val t = stamp
            for (action in 0..1) {
                val e = android.view.MotionEvent.obtain(t,stamp,action,point.x*.5f,1495f,0)
                e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                inst.sendPointerSync(e)
                e.recycle()
                SystemClock.sleep(65)
            }
            return
        }
        val end = stamp + 5000
        while (stamp < end) {
            var n = node(inst.uiAutomation.rootInActiveWindow,label)
            while (n != null) {
                if (n.isEnabled && n.isClickable && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
                n = n.parent
            }
            SystemClock.sleep(100)
        }
        error("Missing action $label")
    }

    @Test fun completeBatches() {
        val args = InstrumentationRegistry.getArguments()
        org.junit.Assume.assumeTrue(args.getString("voiceJourney") == "true")
        check(ctx.packageName.endsWith(".audit"))
        val language = args.getString("language") ?: "en"
        val mode = args.getString("batch") ?: "rating"
        val log = File(ctx.filesDir, "matrix-$mode.tsv")
        val timing = File(ctx.filesDir,"timing-$mode.tsv")
        timing.writeText("")
        log.writeText("")
        val db = SmrutraDb.get(ctx, demo = true)
        val store = Store(db)
        val now = java.time.Instant.now().epochSecond
        val history = CopyOnWriteArrayList<String>()
        ctx.getSharedPreferences("demo_device_study",0).edit().putBoolean("without_clues",true).commit()
        ctx.getSharedPreferences("profiles",0).edit().putBoolean("demo",true).commit()
        ctx.getSharedPreferences("demo_device_feedback",0).edit().putBoolean("enabled",true)
            .putBoolean("speech",true).putFloat("speechVolume",.85f).commit()
        ctx.getSharedPreferences("demo_journey",0).edit().clear().commit()
        runBlocking { store.resetDemoProgress(ctx) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { app = ViewModelProvider(it)[AppController::class.java] }
            waitFor("library") { app.isJourneyDemo && app.library != null && app.voice.output != null && app.voice.indexed }
            val lib = app.library!!
            val pool = lib.items.filter { it.language == language }.sortedBy { it.id }
            check(pool.size == (if (language == "hi") 18 else 36) && app.voice.clips.count { it.course == language } == pool.size*3)
            val bank = RecognitionBank(pool)
            main {
                val real = app.voice.output!!
                app.voice.output = object : VoiceOutput by real {
                    override fun request(clip: VoiceClip, accepted: () -> Unit, done: (Boolean) -> Unit) {
                        val token = clip.id + "/" + clip.role
                        real.request(clip, {
                            history.add("$stamp start $token")
                            events.add("start $token")
                            android.util.Log.i("AvaAudit", "$stamp start $token")
                            accepted()
                        }) { ok ->
                            history.add("$stamp end $token $ok")
                            events.add("end $token $ok")
                            android.util.Log.i("AvaAudit", "$stamp end $token $ok")
                            done(ok)
                        }
                    }
                }
            }
            fun expect(item: Item, vararg roles: String) {
                val expected = roles.flatMap {
                    val token = item.senseId + "/" + it
                    listOf("start $token","end $token true")
                }
                waitFor(expected.toString()) { events.size >= expected.size && !app.voice.playing && !app.busy }
                check(events == expected) { "$events != $expected" }
                log.appendText("$stamp\t${item.senseId}\t${roles.joinToString(",")}\tOK\n")
                timing.appendText(history.joinToString("\n",postfix="\n"))
                history.clear()
                events.clear()
            }
            fun close() {
                main { app.closeMeaning(null,false,null) }
                waitFor("closed") { app.page != Page.Rating && !app.busy }
                SystemClock.sleep(180)
            }
            fun runPlan(plan: PlannedJourney) {
                main { app.startJourney(plan) }
                for (slot in plan.slots) {
                    val item = pool.single { it.id == slot.itemId }
                    expect(item, "target")
                    if (plan.plan.mode == "Recognition") {
                        val choice = if (slot.ordinal%2 == 0) item.meaning else slot.recognitionChoices!!.first { it != item.meaning }
                        main { app.recognizeMeaning(slot,choice) }
                    } else click("Show answer")
                    expect(item, "meaning","example")
                    if (plan.plan.mode != "Recognition") {
                        main { app.rateMeaning(slot, listOf("Again","Hard","Good","Easy")[slot.ordinal%4]) }
                        waitFor("grade") { !app.busy && app.meaningPlan!!.slots[slot.ordinal].resolved }
                    }
                    SystemClock.sleep(180)
                    click("Continue")
                    waitFor("advance") { !app.busy }
                }
                SystemClock.sleep(500)
                check(app.meaningPlan!!.slots.all { it.resolved })
                close()
            }
            fun create(kind: String, group: List<Item>, index: Int): PlannedJourney {
                val plan = JourneyPlan(UUID.randomUUID().toString(),language,localDay(now)-50-index,kind,group.size)
                val slots = group.mapIndexed { i, item -> JourneySlot(plan.id,i,item.id,item.revision,null,
                    recognitionChoicesJson = if (kind == "Recognition") org.json.JSONArray(bank.choices(item)!!).toString() else null) }
                runBlocking { db.dao().addJourneyPlan(plan); db.dao().addJourneySlots(slots) }
                return PlannedJourney(plan,slots)
            }
            when (mode) {
                "reopen" -> {
                    val plan = create("Recognition",pool.filter { bank.choices(it) != null },0)
                    val item = pool.single { it.id == plan.slots.first().itemId }
                    main { app.startJourney(plan) }
                    expect(item,"target")
                    main { app.closeMeaning(plan.slots.first(),false,null) }
                    waitFor("back") { app.page == Page.Today && !app.busy }
                    val reopened = runBlocking { store.journeySnapshot(plan.plan.id) }!!
                    check(reopened.checkpoint != null)
                    main { app.startJourney(reopened) }
                    expect(item,"target")
                    scenario.recreate()
                    scenario.onActivity { app = ViewModelProvider(it)[AppController::class.java] }
                    SystemClock.sleep(950)
                    check(events.isEmpty() && !app.voice.playing)
                    close()
                }
                "recall" -> {
                    pool.chunked(4).forEachIndexed { i,group ->
                        if (i < (args.getString("from")?.toInt() ?: 0)) return@forEachIndexed
                        main { app.start(group) }
                        group.forEachIndexed { n,item ->
                            waitFor("prompt") { app.card?.item == item && app.voice.current?.item == item &&
                                app.voice.current?.phase == SpokenPhase.Clue }
                            check(events.isEmpty())
                            main {
                                if (n == 2) {
                                    app.checkAnswer(true)
                                } else {
                                    app.card = app.card!!.copy(answer = if (n==1) "typo" else item.form)
                                    app.checkAnswer()
                                    app.checkAnswer()
                                }
                            }
                            expect(item,"target","example")
                            check(!app.voice.locked)
                            main {
                                if (app.card?.saved != true) {
                                    app.rate("good")
                                    app.rate("good")
                                }
                            }
                            waitFor("saved") { !app.busy && app.card!!.saved }
                            main { app.advance() }
                        }
                        waitFor("summary") { app.page == Page.Summary && app.results.total == group.size }
                        main { app.leaveSummary() }
                        SystemClock.sleep(450)
                    }
                    check(runBlocking { store.library() }.activity.size == pool.size - 4*(args.getString("from")?.toInt() ?: 0))
                }
                "contrast" -> pool.filter { lib.contextExercise(it)?.second?.optString("type") == "contrast" }
                    .forEachIndexed { i,item ->
                        val plan = create("Context",listOf(item),i)
                        main { app.startJourney(plan); app.nextAuxiliaryTurn(true) }
                        SystemClock.sleep(450)
                        main { app.editAuxiliary(item.form); app.checkAuxiliary() }
                        waitFor("contrast") { !app.busy && app.auxiliary?.correct != null }
                        SystemClock.sleep(400)
                        check(events.isEmpty() && app.voice.current?.phase == SpokenPhase.Silent)
                        log.appendText("$stamp\t${item.senseId}\tsilent\tOK\n")
                        main { app.stopAuxiliary() }
                        waitFor("contrast exit") { !app.busy && app.page != Page.Auxiliary }
                    }
                "rating" -> pool.chunked(4).forEachIndexed { i, group ->
                    if (i >= (args.getString("from")?.toInt() ?: 0)) runPlan(create("MeaningRating",group,i))
                }
                "recognition" -> {
                    val choices = pool.filter { bank.choices(it)!=null }
                    check(choices.size == 4)
                    val plan = create("Recognition", choices,0)
                    runPlan(plan)
                    runPlan(runBlocking { store.openReplay(plan.plan.id,now) })
                }
                "extra" -> {
                    val plan = create("MeaningRating",pool.take(4),0)
                    runPlan(plan)
                    val extra = runBlocking { store.extraJourneyPath(plan.plan,journeyCourses.first(),now) }
                    runPlan(extra.first())
                }
                "cloze" -> pool.filter { lib.contextExercise(it)?.second?.optString("type") == "cloze" }
                    .forEachIndexed { i,item ->
                        val plan = create("Context",listOf(item),i)
                        main { app.startJourney(plan); app.nextAuxiliaryTurn(true) }
                        SystemClock.sleep(450)
                        check(events.isEmpty())
                        main { app.editAuxiliary(if (i%2==0) item.form else "typo"); app.checkAuxiliary() }
                        expect(item,"target","example")
                        check(!app.voice.locked && app.auxiliary!!.correct == (i%2==0))
                        main { app.stopAuxiliary() }
                        waitFor("context exit") { !app.busy && app.page != Page.Auxiliary }
                    }
                else -> error(mode)
            }
        }
    }
}
