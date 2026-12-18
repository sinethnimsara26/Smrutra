package com.smrutra.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        lastInteraction = android.os.SystemClock.elapsedRealtime()
        return super.dispatchTouchEvent(ev)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableSmrutraEdgeToEdge()
        setContent { SmrutraApp() }
    }
}

internal fun ComponentActivity.enableSmrutraEdgeToEdge() {
    val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = dark, navigationBarStyle = dark)
}

internal enum class Page { Today, Courses, Library, Progress, Settings, Extra, Study, Summary, Auxiliary, Rating }

internal data class Card(
    val item: Item,
    val eventId: String = UUID.randomUUID().toString(),
    val answer: String = "",
    val hintLevel: Int = 0,
    val hintText: String = "",
    val feedback: JSONObject? = null,
    val revealed: Boolean = false,
    val saved: Boolean = false,
    val rehearsal: Boolean = false,
    val letterMask: String? = null,
    val missingLetters: String = "",
    val fullAnswer: Boolean = false,
    val nextLetterMask: String? = null,
    val letterClueReady: Boolean = false,
)

internal data class Results(val correct: Int = 0, val assisted: Int = 0, val missed: Int = 0) {
    val total get() = correct + assisted + missed
}

internal class AppController(
    application: Application,
    private val saved: SavedStateHandle,
) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val scope = viewModelScope
    private val profiles = context.getSharedPreferences("profiles", Context.MODE_PRIVATE)
    val isJourneyDemo = profiles.getBoolean("demo", false)
    private val store = Store(SmrutraDb.get(context, demo = isJourneyDemo))

    private fun profilePreferences(name: String) =
        context.getSharedPreferences(if (isJourneyDemo) "demo_${name}" else name, Context.MODE_PRIVATE)

    fun resetDemoProgress() {
        if (!isJourneyDemo || busy || page != Page.Courses) return
        run {
            withContext(Dispatchers.IO) { store.resetDemoProgress(context) }
            clearAuxiliaryDraft()
            saved.remove<String>("studyDraft")
            feedback.startSession()
            voice.stop()
            soundPrefs.edit().remove("visit").remove("spokenPhase").apply()
            restartProfile()
        }
    }

    fun switchProfile() {
        voice.stop()
        if (busy || page != Page.Courses) return
        if (!profiles.edit().putBoolean("demo", !isJourneyDemo).commit()) {
            notice("Could not switch study profile.")
            return
        }
        restartProfile()
    }

    private fun restartProfile() {
        val intent = android.content.Intent(context, MainActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
    }
    val snackbar = SnackbarHostState()
    val feedback = FeedbackDispatcher()
    val wardrobe = Wardrobe(profilePreferences("wardrobe"))
    private val soundPrefs = profilePreferences("device_feedback")
    var soundEnabled by mutableStateOf(soundPrefs.getBoolean("enabled", false))
        private set
    var soundVolume by mutableStateOf(soundPrefs.getFloat("volume", 0.65f).coerceIn(0f, 1f))
        private set
    private val media = VoicePack(java.io.File(context.noBackupFilesDir, "demo-ava"))
    fun traceVoice(value: String) {
        if (context.packageName.endsWith(".audit")) android.util.Log.i("SmrVoice", value)
    }
    val voice = LessonVoice(::traceVoice).apply {
        consumed = soundPrefs.getString("spokenPhase", "").orEmpty()
        persist = { soundPrefs.edit().putString("spokenPhase", it).apply() }
    }
    private var visit = soundPrefs.getString("visit", "").orEmpty()
    private fun newVisit() {
        visit = UUID.randomUUID().toString()
        soundPrefs.edit().putString("visit", visit).apply()
    }
    fun wordKey(plan: String, ordinal: Int) = "demo/$visit/$plan/$ordinal"

    fun revealMeaning(slot: JourneySlot) {
        val item = library?.items?.firstOrNull { it.id == slot.itemId && it.revision == slot.itemRevision } ?: return
        if (isJourneyDemo && item.hasDemoVoice && !slot.resolved)
            voice.reveal(SpokenQuestion(wordKey(slot.planId, slot.ordinal), item, SpokenPhase.Definition))
    }
    var speechEnabled by mutableStateOf(soundPrefs.getBoolean("speech", isJourneyDemo))
        private set
    var speechVolume by mutableStateOf(soundPrefs.getFloat("speechVolume", .85f))
        private set
    fun speech(enable: Boolean, volume: Float = speechVolume) {
        if (!enable || volume == 0f) voice.stop()
        speechEnabled = enable
        speechVolume = volume.coerceIn(0f, 1f)
        soundPrefs.edit().putBoolean("speech", enable).putFloat("speechVolume", speechVolume).apply()
    }
    var submitting by mutableStateOf(false)
        private set
    private val studyPrefs = profilePreferences("device_study")
    var startWithoutClues by mutableStateOf(studyPrefs.getBoolean("without_clues", false))
        private set

    fun updateCluePreference(enabled: Boolean) {
        startWithoutClues = enabled
        studyPrefs.edit().putBoolean("without_clues", enabled).apply()
    }

    fun setSound(enabled: Boolean) {
        soundEnabled = enabled
        soundPrefs.edit().putBoolean("enabled", enabled).apply()
    }

    fun updateSoundVolume(volume: Float) {
        soundVolume = volume.coerceIn(0f, 1f)
        soundPrefs.edit().putFloat("volume", soundVolume).apply()
    }
    var page by mutableStateOf(Page.Today)
    private val journeyPrefs = profilePreferences("journey")
    var course by mutableStateOf(journeyCourses.first { it.id == journeyPrefs.getString("course", "en") })
        private set
    var recallPath by mutableStateOf<List<PlannedJourney>>(emptyList())
        private set
    var extraOrigin by mutableStateOf<JourneyPlan?>(null)
        private set
    var extraPath by mutableStateOf<List<PlannedJourney>>(emptyList())
        private set

    fun openExtra(origin: PlannedJourney) {
        if (extraOrigin != origin.plan) extraPath = emptyList()
        extraOrigin = origin.plan
        navigate(Page.Extra)
    }

    fun replayJourney(origin: PlannedJourney) {
        if (busy) return
        scope.launch {
            try {
                val replay = withContext(Dispatchers.IO) { store.openReplay(origin.plan.id, now) }
                if (replay.plan.mode != JourneyActivity.Recall.name) {
                    startJourney(replay)
                    return@launch
                }
                val items = library?.items.orEmpty().associateBy(Item::id)
                val remaining = replay.slots.filter { it.completionEventId == null }.map { slot ->
                    checkNotNull(items[slot.itemId]?.takeIf { it.revision == slot.itemRevision }) {
                        "An original question has changed."
                    }
                }
                resumeJourney(replay, remaining, Page.Today, rehearsal = true)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                notice(error.message ?: "Exact review is unavailable.")
            }
        }
    }

    suspend fun refreshExtra(origin: JourneyPlan, timestamp: Long) {
        val plans = withContext(Dispatchers.IO) { store.extraJourneyPath(origin, course, timestamp) }
        if (extraOrigin == origin) extraPath = plans
    }

    val summaryReturnsToExtra get() = studyOrigin == Page.Extra

    fun leaveSummary() { page = studyOrigin }
    private var sessionPlanId: String? = null
    var rachelLessonDay by mutableStateOf<Long?>(null)
        private set

    var meaningPlan by mutableStateOf<PlannedJourney?>(null)
        private set

    fun advanceMeaning(onSaved: () -> Unit) = run {
        voice.stop()
        val plan = meaningPlan ?: return@run
        withContext(Dispatchers.IO) { store.clearMeaningCheckpoint(plan.plan.id) }
        meaningPlan = plan.copy(checkpoint = null)
        if (plan.slots.all { it.resolved }) {
            clearAuxiliaryDraft()
            feedback.send("meaning-complete:${plan.plan.id}", FeedbackEvent.Complete)
        }
        onSaved()
    }

    fun closeMeaning(slot: JourneySlot?, revealed: Boolean, selected: String?) {
        voice.stop()
        if (busy) return
        val plan = meaningPlan ?: return
        run {
            if (slot != null) {
                val checkpoint = JourneyCheckpoint(plan.plan.id, slot.ordinal,
                    java.util.UUID.randomUUID().toString(), selected.orEmpty(), "", 0, revealed, false)
                withContext(Dispatchers.IO) { store.saveJourneyCheckpoint(checkpoint) }
                recallPath = recallPath.map { if (it.plan.id == plan.plan.id) plan.copy(checkpoint = checkpoint) else it }
            }
            clearAuxiliaryDraft()
            page = if (plan.plan.activity.startsWith("Extra")) Page.Extra else Page.Today
        }
    }

    fun rateMeaning(slot: JourneySlot, rating: String) = run {
        voice.stop()
        val plan = meaningPlan ?: return@run
        val day = localDay(Instant.now().epochSecond)
        withContext(Dispatchers.IO) { store.rateMeaning(plan.plan.id, slot.ordinal, rating, day) }
        feedback.send("rating:${plan.plan.id}:${slot.ordinal}", when (rating) {
            "Again" -> FeedbackEvent.Next
            "Hard" -> FeedbackEvent.Assisted
            else -> FeedbackEvent.Correct
        })
        meaningPlan = plan.copy(slots = plan.slots.map {
            if (it.ordinal == slot.ordinal) it.copy(completionDay = day, selfRating = rating) else it
        })
    }

    fun recognizeMeaning(slot: JourneySlot, selected: String) = run {
        voice.stop()
        val plan = meaningPlan ?: return@run
        val day = localDay(Instant.now().epochSecond)
        val correct = withContext(Dispatchers.IO) { store.recognizeMeaning(plan.plan.id, slot.ordinal, selected, day) }
        meaningPlan = plan.copy(slots = plan.slots.map {
            if (it.ordinal == slot.ordinal) it.copy(completionDay = day, recognized = correct) else it
        })
        val item = library?.items?.find { it.id == slot.itemId && it.revision == slot.itemRevision }
        val event = if (correct) FeedbackEvent.Correct else FeedbackEvent.Missed
        if (isJourneyDemo && item?.hasDemoVoice == true) voice.result(item, event, recognition = true,
            visit = wordKey(plan.plan.id, slot.ordinal))
        else feedback.send("${plan.plan.id}:${slot.ordinal}", event)
    }

    fun chooseCourse(selected: JourneyCourse) {
        voice.stop()
        if (course != selected) recallPath = emptyList()
        course = selected
        journeyPrefs.edit().putString("course", selected.id).apply()
        navigate(Page.Today)
    }

    suspend fun refreshRecallPath(selected: JourneyCourse, timestamp: Long) {
        val plans = withContext(Dispatchers.IO) { store.recallPath(selected, timestamp) }
        if (course == selected) recallPath = plans
    }

    private var auxiliaryExtraOriginId: String? = null

    fun persistAuxiliaryDraft(slot: JourneySlot, answer: String, position: Int, revealed: Boolean) {
        val draft = JSONObject()
            .put("plan", slot.planId).put("ordinal", slot.ordinal).put("answer", answer)
            .put("position", position).put("revealed", revealed)
            .put("origin", auxiliaryExtraOriginId)
            .toString()
        if (saved.get<String>("journeyLesson") == draft) return
        saved["journeyLesson"] = draft
        journeyPrefs.edit().putString("journeyLesson", draft).apply()
    }

    private fun clearAuxiliaryDraft() {
        saved.remove<String>("journeyLesson")
        journeyPrefs.edit().remove("journeyLesson").apply()
    }

    private suspend fun restoreAuxiliaryLesson(): Boolean {
        val raw = saved.get<String>("journeyLesson") ?: journeyPrefs.getString("journeyLesson", null) ?: return false
        val draft = JSONObject(raw)
        val plan = withContext(Dispatchers.IO) { store.journeySnapshot(draft.getString("plan")) } ?: return false
        if (plan.plan.courseId != course.id) return false
        val ordinal = draft.optInt("ordinal", -1)
        val checkpoint = plan.slots.getOrNull(ordinal)?.let { slot ->
            JourneyCheckpoint(plan.plan.id, slot.ordinal, java.util.UUID.randomUUID().toString(),
                draft.optString("answer"), draft.optInt("position").toString(), 0,
                draft.optBoolean("revealed"), false)
        }
        val origin = draft.optString("origin")
        if (origin.isNotBlank()) {
            extraOrigin = withContext(Dispatchers.IO) { store.journeyPlan(origin) }
        }
        startJourney(plan.copy(checkpoint = checkpoint), restoring = true)
        return page == Page.Auxiliary || page == Page.Rating
    }

    fun startJourney(plan: PlannedJourney, restoring: Boolean = false) {
        if (busy) return
        val outfitDay = extraOrigin?.day?.takeIf { plan.plan.activity.startsWith("Extra") } ?: plan.plan.day
        auxiliaryExtraOriginId = extraOrigin?.id?.takeIf { plan.plan.activity.startsWith("Extra") }
        if (plan.plan.mode == JourneyActivity.Context.name) {
            val slot = plan.slots.singleOrNull()?.takeUnless { it.resolved && !restoring } ?: return
            val snapshot = library ?: return
            val item = snapshot.items.firstOrNull { it.id == slot.itemId && it.revision == slot.itemRevision }
            val content = item?.let(snapshot::contextExercise)
            if (item == null || content == null) {
                notice("The planned exercise has changed.")
                return
            }
            val checkpoint = plan.checkpoint
            rachelLessonDay = outfitDay
            if (!restoring) newVisit()
            auxiliary = AuxiliarySession(item, content.first, content.second,
                turn = checkpoint?.missing?.toIntOrNull() ?: 0,
                draft = checkpoint?.answer.orEmpty(), correct = slot.recognized, journeySlot = slot)
            if (!restoring) persistAuxiliaryDraft(slot, auxiliary?.draft.orEmpty(), auxiliary?.turn ?: 0, false)
            page = Page.Auxiliary
            return
        }
        if (plan.plan.mode == JourneyActivity.MeaningRating.name ||
            plan.plan.mode == JourneyActivity.Recognition.name) {
            rachelLessonDay = outfitDay
            if (!restoring) newVisit()
            meaningPlan = plan
            if (!restoring) {
                val slot = plan.checkpoint?.let { plan.slots.getOrNull(it.ordinal) }
                    ?: plan.slots.firstOrNull { !it.resolved }
                if (slot != null) persistAuxiliaryDraft(slot, plan.checkpoint?.answer.orEmpty(), 0,
                    plan.checkpoint?.fullAnswer == true)
            }
            navigate(Page.Rating)
            return
        }
        val snapshot = library ?: return
        val eligible = snapshot.recallCandidates(course).filter { it.availableAt <= now }
            .mapTo(mutableSetOf(), RecallCandidate::occurrence)
        val items = snapshot.items.associateBy(Item::id)
        val unanswered = plan.slots.filter { it.completionEventId == null && it.occurrence in eligible }
            .mapNotNull { slot -> items[slot.itemId]?.takeIf { it.revision == slot.itemRevision } }
        if (unanswered.isEmpty()) {
            notice("There are no eligible questions left in this activity.")
            return
        }
        val origin = page
        scope.launch {
            try {
                resumeJourney(plan, unanswered, origin)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                notice(error.message ?: "Could not resume the activity.")
            }
        }
    }

    private suspend fun resumeJourney(plan: PlannedJourney, items: List<Item>, origin: Page, rehearsal: Boolean = false) {
        val checkpoint = withContext(Dispatchers.IO) { store.journeyCheckpoint(plan.plan.id) }
        val slot = checkpoint?.let { plan.slots.getOrNull(it.ordinal) }
        val item = slot?.let { saved -> items.firstOrNull { it.id == saved.itemId && it.revision == saved.itemRevision } }
        val feedback = if (checkpoint?.checked == true && item != null) withContext(Dispatchers.IO) {
            store.question(item.id, false, checkpoint.answer).getJSONObject("feedback")
        } else null
        if (page != origin || busy) return
        val remaining = if (item == null) items else items.dropWhile { it != item }
        start(remaining, origin, rehearsal, plan.plan.id)
        rachelLessonDay = extraOrigin?.day?.takeIf { origin == Page.Extra } ?: plan.plan.day
        if (checkpoint != null && item != null) {
            card = card?.copy(eventId = checkpoint.eventId, answer = checkpoint.answer,
                missingLetters = checkpoint.missing, hintLevel = checkpoint.hintLevel,
                fullAnswer = checkpoint.fullAnswer, feedback = feedback)
            if (feedback != null) celebrated.add(checkpoint.eventId)
        }
    }
    var library by mutableStateOf<Library?>(null)
    var libraryFailed by mutableStateOf(false)
        private set
    var now by mutableStateOf(Instant.now().epochSecond)
    var pendingImport by mutableStateOf<ImportPreview?>(null)
    var pendingRestore by mutableStateOf<RestorePreview?>(null)
    var card by mutableStateOf<Card?>(null)
    var queue by mutableStateOf<List<Item>>(emptyList())
        private set
    var sessionSize by mutableStateOf(0)
        private set
    var results by mutableStateOf(Results())
        private set
    var busy by mutableStateOf(false)
        private set
    var launchExport by mutableStateOf(false)
        private set
    private val staging = File(context.noBackupFilesDir, "exports")
    private fun snapshot(id: String) = File(staging, UUID.fromString(id).toString())

    init {
        scope.launch {
            withContext(Dispatchers.IO) {
                val cutoff = System.currentTimeMillis() - 86_400_000
                staging.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
            }
        }
    }

    suspend fun reload() {
        library = withContext(Dispatchers.IO) { store.library() }
        libraryFailed = false
        now = Instant.now().epochSecond
    }

    suspend fun openLibrary() {
        if (library != null) return
        try {
            if (isJourneyDemo) withContext(Dispatchers.IO) {
                store.populateJourneyDemo(context, Instant.now().epochSecond)
                voice.clips = media.load()
                voice.indexed = true
            }
            reload()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            libraryFailed = true
            notice(error.message ?: "The library couldn't open.")
            return
        }
        try {
            if (restoreAuxiliaryLesson()) return
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            notice("The open lesson could not be restored.")
        }
        clearAuxiliaryDraft()
        val draft = saved.get<String>("studyDraft") ?: return
        try {
            val data = JSONObject(draft)
            val activePage = Page.valueOf(data.getString("page"))
            val items = checkNotNull(library).items.associateBy(Item::id)
            val ids = data.getJSONArray("queue")
            val restoredQueue = List(ids.length()) { index -> items.getValue(ids.getString(index)) }
            val storedCard = data.optJSONObject("card")
            val restoredCard = storedCard?.let {
                val item = items.getValue(it.getString("item"))
                check(item.revision == it.getLong("revision"))
                val answer = it.getString("answer")
                val checked = if (it.getBoolean("checked")) withContext(Dispatchers.IO) {
                    store.question(item.id, false, answer).getJSONObject("feedback")
                } else null
                val id = it.getString("event")
                if (checked != null) celebrated.add(id)
                Card(item, id, answer, it.getInt("hintLevel"), it.getString("hintText"),
                    checked, it.getBoolean("revealed"), it.getBoolean("saved"), it.getBoolean("rehearsal"),
                    it.optString("mask").takeIf(String::isNotEmpty), it.getString("missing"), it.getBoolean("full"),
                    it.optString("nextMask").takeIf(String::isNotEmpty), it.optBoolean("clueReady"))
            }
            queue = restoredQueue
            card = restoredCard
            sessionSize = data.getInt("size")
            sessionPlanId = data.optString("planId").ifBlank { null }
            rachelLessonDay = if (data.has("outfitDay")) data.getLong("outfitDay") else null
            sessionId = data.getString("session")
            sessionWithoutClues = data.optBoolean("withoutClues")
            sessionRehearsal = data.optBoolean("sessionRehearsal")
            finishedSession = data.optBoolean("finishedSession", true)
            studyOrigin = Page.valueOf(data.getString("origin"))
            if (studyOrigin == Page.Extra) {
                val originId = data.getString("extraOriginId")
                extraOrigin = withContext(Dispatchers.IO) { store.journeyPlan(originId) }
                if (extraOrigin == null) studyOrigin = Page.Today
            }
            results = Results(data.getInt("correct"), data.getInt("assisted"), data.getInt("missed"))
            if (activePage == Page.Summary) celebrated.add("session:$sessionId")
            page = activePage
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            saved.remove<String>("studyDraft")
        }
    }

    fun studyDraft(): String? {
        if (page != Page.Study && page != Page.Summary) return null
        val active = card?.let {
            JSONObject().put("item", it.item.id).put("revision", it.item.revision).put("event", it.eventId)
                .put("answer", it.answer).put("hintLevel", it.hintLevel).put("hintText", it.hintText)
                .put("checked", it.feedback != null).put("revealed", it.revealed).put("saved", it.saved)
                .put("rehearsal", it.rehearsal).put("mask", it.letterMask.orEmpty())
                .put("missing", it.missingLetters).put("full", it.fullAnswer)
                .put("nextMask", it.nextLetterMask.orEmpty()).put("clueReady", it.letterClueReady)
        }
        return JSONObject().put("page", page.name).put("queue", JSONArray(queue.map(Item::id)))
            .put("card", active ?: JSONObject.NULL).put("size", sessionSize).put("session", sessionId)
            .put("withoutClues", sessionWithoutClues)
            .put("sessionRehearsal", sessionRehearsal)
            .put("finishedSession", finishedSession)
            .put("outfitDay", rachelLessonDay ?: localDay(now))
            .put("planId", sessionPlanId.orEmpty())
            .put("extraOriginId", extraOrigin?.id.orEmpty())
            .put("origin", studyOrigin.name).put("correct", results.correct).put("assisted", results.assisted)
            .put("missed", results.missed).toString()
    }

    fun persistStudyDraft(draft: String?) { saved["studyDraft"] = draft }

    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notice(e.message ?: "Smrutra could not complete this action.")
            } catch (e: LinkageError) {
                notice("The native FSRS library is unavailable on this build.")
            } finally {
                busy = false
            }
        }
    }

    private fun notice(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    fun open(uri: Uri, restore: Boolean) = run {
        val max = if (restore) 8 * 1024 * 1024 + 16 * 1024 else 1024 * 1024 + 16 * 1024
        val bytes = withContext(Dispatchers.IO) { readUri(context, uri, if (!restore && isJourneyDemo) 4194304 else max) }
        if (!restore && bytes.take(4).toByteArray().decodeToString() in setOf("SMA1", "SMA2")) {
            require(isJourneyDemo) { "Open the Demo library to import lesson audio." }
            val items = requireNotNull(library).items
            voice.stop()
            voice.clips = withContext(Dispatchers.IO) {
                val imported = media.install(bytes, items)
                media.load().also { check(it == imported) { "Demo audio verification failed. Reimport the pack." } }
            }
            voice.indexed = true
            notice("Speech · ${voice.clips.size} clips installed in Demo")
            return@run
        }
        require(bytes.size <= max)
        if (restore) {
            pendingRestore = withContext(Dispatchers.IO) { store.previewRestore(bytes) }
        } else {
            pendingImport = withContext(Dispatchers.IO) {
                val column = android.provider.OpenableColumns.DISPLAY_NAME
                val filename = context.contentResolver.query(uri, arrayOf(column), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }.orEmpty()
                val suggestion = filename.substringBeforeLast('.').replace('_', ' ').take(60).trim()
                store.previewImport(bytes).copy(suggestedDeck = suggestion)
            }
        }
    }

    fun loadDemo(learning: Boolean = false) = run {
        pendingImport = withContext(Dispatchers.IO) {
            context.assets.open(if (learning) "learning-demo.smrpack" else "demo.smrpack").use { input ->
                store.previewImport(input.readBytes())
            }
        }
    }

    fun apply(preview: ImportPreview, destination: ImportDeck = ImportDeck.LanguageDefaults) = run {
        withContext(Dispatchers.IO) { store.applyImport(preview, destination) }
        pendingImport = null
        reload()
        notice(if (preview.added + preview.updated == 0) "Your library already has this content." else "Content imported.")
    }

    fun renameDeck(id: String, name: String) = run {
        withContext(Dispatchers.IO) { store.renameDeck(id, name) }
        reload()
    }

    fun moveItem(itemId: String, deckId: String) = run {
        withContext(Dispatchers.IO) { store.moveItem(itemId, deckId) }
        reload()
    }

    fun restore(preview: RestorePreview) = run {
        withContext(Dispatchers.IO) { store.applyRestore(preview) }
        clearAuxiliaryDraft()
        pendingRestore = null
        reload()
        notice(if (isJourneyDemo) "Backup restored. Demo audio stays local. Reimport the audio pack if needed." else "Backup restored.")
    }

    fun prepareBackup() = run {
        val id = UUID.randomUUID().toString()
        withContext(Dispatchers.IO) {
            staging.mkdirs()
            val file = snapshot(id)
            try {
                file.writeBytes(store.export())
            } catch (error: Exception) {
                file.delete()
                throw error
            }
        }
        saved["export"] = id
        launchExport = true
    }

    fun pickerOpened() { launchExport = false }

    fun saveBackup(uri: Uri?, launchFailed: Boolean = false) = run {
        val id = saved.remove<String>("export") ?: error("Backup interrupted. Export again.")
        val file = snapshot(id)
        try {
            if (uri == null) {
                notice(if (launchFailed) "Could not open the file picker." else "Backup cancelled.")
                return@run
            }
            withContext(Dispatchers.IO) {
                val bytes = file.readBytes()
                val resolver = context.contentResolver
                checkNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
                checkNotNull(resolver.openInputStream(uri)).use { input ->
                    check(bytes.inputStream().buffered().use { expected ->
                        input.buffered().use { actual -> streamsMatch(expected, actual) }
                    })
                }
            }
            notice("Backup exported and verified.")
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            notice("Backup could not be verified. Discard the incomplete file and export again.")
        } finally {
            file.delete()
        }
    }

    fun preferences(value: Settings) = run {
        withContext(Dispatchers.IO) { store.settings(value) }
        reload()
    }

    var auxiliary by mutableStateOf<AuxiliarySession?>(null)
        private set

    fun startAuxiliary(item: Item, lesson: JSONObject, exercise: JSONObject) {
        if (busy) return
        newVisit()
        auxiliary = AuxiliarySession(item, lesson, exercise)
        page = Page.Auxiliary
    }

    fun stopAuxiliary() {
        voice.stop()
        if (busy) return
        val session = auxiliary ?: return
        val slot = session.journeySlot
        if (slot == null) {
            auxiliary = null
            page = Page.Library
            return
        }
        run {
            if (session.correct == null) {
                val draft = JourneyCheckpoint(slot.planId, slot.ordinal, java.util.UUID.randomUUID().toString(),
                    session.draft, session.turn.toString(), 0, false, false)
                withContext(Dispatchers.IO) { store.saveJourneyCheckpoint(draft) }
            } else withContext(Dispatchers.IO) { store.clearMeaningCheckpoint(slot.planId) }
            clearAuxiliaryDraft()
            auxiliary = null
            page = if (withContext(Dispatchers.IO) { store.journeyPlan(slot.planId) }
                    ?.activity?.startsWith("Extra") == true) Page.Extra else Page.Today
        }
    }

    fun nextAuxiliaryTurn(skip: Boolean) {
        val current = auxiliary ?: return
        val count = current.turns?.length() ?: 0
        val turn = if (skip) count else minOf(count, current.turn + 1)
        auxiliary = current.copy(turn = turn)
        current.journeySlot?.let { persistAuxiliaryDraft(it, current.draft, turn, false) }
    }

    fun editAuxiliary(answer: String) {
        val current = auxiliary ?: return
        if (!busy && current.correct == null && answer.length <= 512) {
            auxiliary = current.copy(draft = answer)
            current.journeySlot?.let { persistAuxiliaryDraft(it, answer, current.turn, false) }
        }
    }

    fun auxiliaryKey(session: AuxiliarySession) =
        wordKey(session.journeySlot?.planId ?: session.item.id, session.journeySlot?.ordinal ?: 0)

    fun checkAuxiliary() = run {
        val current = auxiliary ?: return@run
        voice.stop()
        if (current.draft.isBlank() || current.correct != null) return@run
        val correct = withContext(Dispatchers.IO) {
            val slot = current.journeySlot
            if (slot != null)
                store.completeContext(slot, current.exercise.getString("id"), current.draft, localDay(now))
            else if (current.exercise.getString("type") == "recall")
                store.question(current.item.id, false, current.draft).getJSONObject("feedback").getBoolean("correct")
            else store.checkAuxiliary(current.item.id, current.exercise.getString("id"), current.draft)
        }
        auxiliary = current.copy(correct = correct)
        val event = if (correct) FeedbackEvent.Assisted else FeedbackEvent.Missed
        if (isJourneyDemo && current.item.hasDemoVoice && current.exercise.getString("type") in listOf("cloze", "recall"))
            voice.result(current.item, event, visit = auxiliaryKey(current), phase = current.copy(correct = correct).safePhase())
        else feedback.send(null, event)
    }


    private var studyOrigin = Page.Today
    private var sessionWithoutClues = false
    var sessionRehearsal = false
        private set
    var finishedSession by mutableStateOf(false)
        private set
    var sessionId = ""
        private set
    private val celebrated = mutableSetOf<String>()

    fun beginCelebration(eventId: String): Boolean = celebrated.add(eventId)

    suspend fun prepareLetterClue(requested: Card) {
        if (requested.fullAnswer || requested.rehearsal || requested.letterClueReady) return
        val clues = if (requested.item.form.all { it in ' '..'~' }) {
            try {
                withContext(Dispatchers.IO) { store.question(requested.item.id, true).optJSONArray("letter_clues") }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                notice(error.message ?: "Could not prepare letter clues.")
                null
            }
        } else null
        val mask = clues?.optString(0)
        val active = card ?: return
        if (active.eventId == requested.eventId && active.feedback == null && !active.fullAnswer) {
            val next = clues?.takeUnless { it.isNull(1) }?.optString(1)
            card = active.copy(letterMask = if (active.hintLevel == 2) next ?: mask else mask,
                hintLevel = maxOf(active.hintLevel, if (mask?.any { it.isLetterOrDigit() } == true) 1 else 0),
                nextLetterMask = next.takeUnless { active.hintLevel == 2 }, letterClueReady = true)
        }
    }

    fun revealExtraLetter() {
        val active = card ?: return
        val mask = active.letterMask ?: return
        val next = active.nextLetterMask ?: return
        if (busy || active.feedback != null || active.fullAnswer) return
        val blank = mask.indices.first { mask[it] == LETTER_SLOT && next[it] != LETTER_SLOT }
        val inputIndex = mask.take(blank).count { it == LETTER_SLOT }
        val input = active.missingLetters
        card = active.copy(letterMask = next, nextLetterMask = null, hintLevel = 2,
            missingLetters = if (inputIndex < input.length) input.removeRange(inputIndex, inputIndex + 1) else input)
        feedback.send("${active.eventId}:extra", FeedbackEvent.Hint)
    }

    fun useFullAnswer() {
        val active = card ?: return
        if (!busy && active.feedback == null) card = active.copy(fullAnswer = true, answer = "")
    }

    fun start(items: List<Item>, origin: Page = Page.Today, rehearsal: Boolean = false, planId: String? = null) {
        if (items.isEmpty() || busy) return
        feedback.startSession()
        celebrated.clear()
        studyOrigin = origin
        rachelLessonDay = localDay(now)
        sessionPlanId = planId
        queue = if (planId == null) items.take(12) else items
        sessionSize = queue.size
        results = Results()
        finishedSession = false
        sessionWithoutClues = startWithoutClues
        sessionRehearsal = rehearsal
        card = Card(queue.first(), rehearsal = rehearsal, fullAnswer = sessionWithoutClues)
        sessionId = checkNotNull(card).eventId
        page = Page.Study
    }

    fun hint() = run {
        val current = card ?: return@run
        if (current.feedback != null || current.hintLevel >= 2) return@run
        val hints = withContext(Dispatchers.IO) { store.question(current.item.id, true) }
        val level = current.hintLevel + 1
        val text = if (level == 1) hints.getString("length_hint") else hints.getJSONObject("question").getString("hint")
        card = current.copy(hintLevel = level, hintText = text)
        feedback.send("${current.eventId}:$level", FeedbackEvent.Hint)
    }

    fun checkAnswer(reveal: Boolean = false) = run {
        val original = card ?: return@run
        val mask = original.letterMask?.takeUnless { original.fullAnswer }
        val current = if (mask != null && !reveal) {
            val answer = completeLetterClue(mask, original.missingLetters) ?: return@run
            original.copy(answer = answer)
        } else original
        if (current.feedback != null || current.saved || (!reveal && current.answer.isBlank())) return@run
        voice.stop()
        val feedback = withContext(Dispatchers.IO) {
            store.question(current.item.id, false, current.answer).getJSONObject("feedback")
        }
        val checked = current.copy(feedback = feedback, revealed = reveal)
        val missed = reveal || !feedback.getBoolean("correct")
        val assisted = checked.hintLevel > 0 || checked.rehearsal
        submitting = true
        try {
            card = checked
            if (missed) save(checked, "again")
            else if (assisted) save(checked, "good")
            val outcome = when {
                missed -> FeedbackEvent.Missed
                assisted -> FeedbackEvent.Assisted
                else -> FeedbackEvent.Correct
            }
            persistStudyDraft(studyDraft())
            if (isJourneyDemo && checked.item.hasDemoVoice) voice.result(checked.item, outcome, visit = "demo/$sessionId/${checked.eventId}")
            else this.feedback.send(checked.eventId, outcome)
        } finally { submitting = false }
    }

    fun rate(rating: String) = run {
        val current = card ?: return@run
        if (voice.locked || voice.waiting || current.saved || current.feedback == null) return@run
        voice.stop()
        save(current, rating)
        if (current.item.hasDemoVoice && isJourneyDemo) feedback.send(current.eventId, FeedbackEvent.Next)
    }

    private suspend fun save(current: Card, rating: String) {
        val timestamp = Instant.now().epochSecond
        val event = withContext(Dispatchers.IO) {
            store.review(current.item.id, current.item.revision, current.eventId, current.answer, current.hintLevel > 0,
                current.revealed, rating, timestamp, localDay(timestamp), current.rehearsal,
                sessionPlanId?.takeUnless { current.rehearsal && !sessionRehearsal }?.let { plan ->
                    checkNotNull(store.recallSlot(plan, current.item.id)) { "The study plan is no longer available." }
                })
        }
        val before = library?.progression
        val outcome = when {
            !event.getBoolean("first_answer_correct") || current.revealed || event.optString("rating") == "again" -> FeedbackEvent.Missed
            event.getBoolean("hint_used") || current.rehearsal && !sessionRehearsal -> FeedbackEvent.Assisted
            else -> FeedbackEvent.Correct
        }
        results = when (outcome) {
            FeedbackEvent.Missed -> results.copy(missed = results.missed + 1)
            FeedbackEvent.Assisted -> results.copy(assisted = results.assisted + 1)
            else -> results.copy(correct = results.correct + 1)
        }
        card = current.copy(saved = true)
        reload()
        if (!submitting && (!current.item.hasDemoVoice || !isJourneyDemo) && (outcome != FeedbackEvent.Missed || current.revealed || !event.getBoolean("first_answer_correct"))) {
            feedback.send(current.eventId, outcome)
        }
        val after = library?.progression
        if (before != null && after != null) {
            val unlocked = after.achievements.zip(before.achievements).firstOrNull { (new, old) -> new.earned && !old.earned }
            if (unlocked != null) {
                if (!submitting || !current.item.hasDemoVoice || !isJourneyDemo) feedback.send(current.eventId, FeedbackEvent.Achievement)
                notice("Achievement earned · ${unlocked.first.title}")
            }
        }
    }

    fun navigate(destination: Page) {
        if (busy || page == destination) return
        voice.stop()
        page = destination
        feedback.send(null, FeedbackEvent.Next)
    }

    fun advance() {
        if (busy || voice.locked || voice.waiting || card?.saved != true) return
        voice.stop()
        val id = card!!.eventId
        queue = queue.drop(1)
        card = queue.firstOrNull()?.let { Card(it, rehearsal = sessionRehearsal, fullAnswer = sessionWithoutClues) }
        if (card == null) {
            finishedSession = true
            page = Page.Summary
            feedback.send(id, FeedbackEvent.Complete)
        } else feedback.send(id, FeedbackEvent.Next)
    }

    fun retryUnaided() {
        if (voice.locked || voice.waiting) return
        voice.stop()
        val current = card ?: return
        if (!busy && current.saved && !current.rehearsal) card = Card(current.item, rehearsal = true)
    }

    fun leaveStudy() {
        voice.stop()
        if (busy) return
        val plan = sessionPlanId
        val active = card
        if (plan != null && active != null && !active.saved && (!active.rehearsal || sessionRehearsal)) {
            run {
                persistJourneyCard(plan, active)
                closeStudy()
            }
        } else closeStudy()
    }

    private suspend fun persistJourneyCard(plan: String, active: Card) = withContext(Dispatchers.IO) {
        val slot = store.recallSlot(plan, active.item.id)
        if (slot != null && slot.itemRevision == active.item.revision) {
            store.saveJourneyCheckpoint(JourneyCheckpoint(plan, slot.ordinal, active.eventId, active.answer,
                active.missingLetters, active.hintLevel, active.fullAnswer, active.feedback != null))
        }
    }

    private fun closeStudy() {
        card = null
        queue = emptyList()
        page = if (results.total > 0) Page.Summary else studyOrigin
    }
}

@Composable
internal fun SmrutraApp() {
    val controller: AppController = viewModel()
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val soundEnabled = controller.soundEnabled
    LaunchedEffect(controller, lifecycle, view, soundEnabled) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // A resumed screen owns its samples. Backgrounding releases them and drops pending cues.
            val player = FeedbackPlayer(view.context, soundEnabled)
            val voice = controller.voice
            fun effect(event: FeedbackEvent): Long {
                val duration = player.play(event, view, if (controller.soundEnabled) controller.soundVolume else 0f,
                    controller.library?.settings?.haptics == true)
                controller.traceVoice("effect $event $duration")
                return duration
            }
            voice.output = PhoneVoice(view.context, {
                if (controller.speechEnabled) controller.speechVolume else 0f
            }, player, ::effect, controller::traceVoice, view::hasWindowFocus)
            try {
                controller.feedback.events.collect { event ->
                    if (event == FeedbackEvent.Complete) voice.stop()
                    if (!voice.playing) effect(event)
                }
            } finally {
                voice.interrupt()
                voice.output = null
                player.close()
            }
        }
    }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) controller.open(uri, false)
    }
    val backupFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) controller.open(uri, true)
    }
    val output = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        controller.saveBackup(it)
    }
    LaunchedEffect(controller) {
        controller.openLibrary()
        snapshotFlow { controller.studyDraft() }.collect(controller::persistStudyDraft)
    }
    LaunchedEffect(controller) {
        while (true) {
            delay(15_000)
            controller.now = Instant.now().epochSecond
        }
    }
    LaunchedEffect(controller.launchExport) {
        if (controller.launchExport) {
            controller.pickerOpened()
            try {
                output.launch("Smrutra-${System.currentTimeMillis()}.smrbackup")
            } catch (_: Exception) {
                controller.saveBackup(null, launchFailed = true)
            }
        }
    }
    BackHandler(controller.page != Page.Today) {
        if (controller.page == Page.Study) controller.leaveStudy()
        else if (controller.page == Page.Auxiliary) controller.stopAuxiliary()
        else if (controller.page == Page.Summary) controller.leaveSummary()
        else if (!controller.busy) controller.page = Page.Today
    }
    SmrutraScreen(controller,
        importPack = { importFile.launch(arrayOf("*/*")) },
        importBackup = { backupFile.launch(arrayOf("*/*")) },
        export = { controller.prepareBackup() })
}

private fun readUri(context: Context, uri: Uri, max: Int): ByteArray {
    val input = checkNotNull(context.contentResolver.openInputStream(uri)) { "Could not open the selected file." }
    return input.use {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            require(out.size() + n <= max) { "Selected file exceeds the size limit." }
            out.write(buffer, 0, n)
        }
        out.toByteArray()
    }
}

private fun streamsMatch(expected: java.io.InputStream, actual: java.io.InputStream): Boolean {
    while (true) {
        val byte = expected.read()
        if (byte != actual.read()) return false
        if (byte == -1) return true
    }
}
