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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SmrutraApp() }
    }
}

internal enum class Page { Today, Library, Progress, Settings, Study, Summary, Auxiliary }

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
    private val store = Store(SmrutraDb.get(context))
    val snackbar = SnackbarHostState()
    val feedback = FeedbackDispatcher()
    private val soundPrefs = context.getSharedPreferences("device_feedback", Context.MODE_PRIVATE)
    var soundEnabled by mutableStateOf(soundPrefs.getBoolean("enabled", false))
        private set
    var soundVolume by mutableStateOf(soundPrefs.getFloat("volume", 0.65f).coerceIn(0f, 1f))
        private set

    fun setSound(enabled: Boolean) {
        soundEnabled = enabled
        soundPrefs.edit().putBoolean("enabled", enabled).apply()
    }

    fun updateSoundVolume(volume: Float) {
        soundVolume = volume.coerceIn(0f, 1f)
        soundPrefs.edit().putFloat("volume", soundVolume).apply()
    }
    var page by mutableStateOf(Page.Today)
    var library by mutableStateOf<Library?>(null)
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
        now = Instant.now().epochSecond
    }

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
        val bytes = withContext(Dispatchers.IO) { readUri(context, uri, max) }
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

    fun restore(preview: RestorePreview) = run {
        withContext(Dispatchers.IO) { store.applyRestore(preview) }
        pendingRestore = null
        reload()
        notice("Backup restored.")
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
        auxiliary = AuxiliarySession(item, lesson, exercise)
        page = Page.Auxiliary
    }

    fun stopAuxiliary() {
        if (busy) return
        auxiliary = null
        page = Page.Library
    }

    fun nextAuxiliaryTurn(skip: Boolean) {
        val current = auxiliary ?: return
        val count = current.turns?.length() ?: 0
        auxiliary = current.copy(turn = if (skip) count else minOf(count, current.turn + 1))
    }

    fun editAuxiliary(answer: String) {
        val current = auxiliary ?: return
        if (!busy && current.correct == null && answer.length <= 512) auxiliary = current.copy(draft = answer)
    }

    fun checkAuxiliary() = run {
        val current = auxiliary ?: return@run
        if (current.draft.isBlank() || current.correct != null) return@run
        val correct = withContext(Dispatchers.IO) {
            if (current.exercise.getString("type") == "recall")
                store.question(current.item.id, false, current.draft).getJSONObject("feedback").getBoolean("correct")
            else store.checkAuxiliary(current.item.id, current.exercise.getString("id"), current.draft)
        }
        auxiliary = current.copy(correct = correct)
        feedback.send(null, if (correct) FeedbackEvent.Assisted else FeedbackEvent.Missed)
    }


    private var studyOrigin = Page.Today

    fun start(items: List<Item>, origin: Page = Page.Today) {
        if (items.isEmpty() || busy) return
        feedback.startSession()
        studyOrigin = origin
        queue = items.take(12)
        sessionSize = queue.size
        results = Results()
        card = Card(queue.first())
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
        val current = card ?: return@run
        if (current.feedback != null || current.saved || (!reveal && current.answer.isBlank())) return@run
        val feedback = withContext(Dispatchers.IO) {
            store.question(current.item.id, false, current.answer).getJSONObject("feedback")
        }
        val checked = current.copy(feedback = feedback, revealed = reveal)
        card = checked
        if (reveal || !feedback.getBoolean("correct")) save(checked, "again")
        else if (checked.hintLevel > 0 || checked.rehearsal) save(checked, "good")
    }

    fun rate(rating: String) = run {
        val current = card ?: return@run
        if (!current.saved && current.feedback != null) save(current, rating)
    }

    private suspend fun save(current: Card, rating: String) {
        val timestamp = Instant.now().epochSecond
        val event = withContext(Dispatchers.IO) {
            store.review(current.item.id, current.item.revision, current.eventId, current.answer, current.hintLevel > 0,
                current.revealed, rating, timestamp, localDay(timestamp), current.rehearsal)
        }
        val before = library?.progression
        val outcome = when {
            !event.getBoolean("first_answer_correct") || current.revealed || event.optString("rating") == "again" -> FeedbackEvent.Missed
            event.getBoolean("hint_used") || current.rehearsal -> FeedbackEvent.Assisted
            else -> FeedbackEvent.Correct
        }
        results = when (outcome) {
            FeedbackEvent.Missed -> results.copy(missed = results.missed + 1)
            FeedbackEvent.Assisted -> results.copy(assisted = results.assisted + 1)
            else -> results.copy(correct = results.correct + 1)
        }
        card = current.copy(saved = true)
        reload()
        feedback.send(current.eventId, outcome)
        val after = library?.progression
        if (before != null && after != null) {
            val unlocked = after.achievements.zip(before.achievements).firstOrNull { (new, old) -> new.earned && !old.earned }
            if (after.level > before.level) {
                feedback.send(current.eventId, FeedbackEvent.LevelUp)
                notice("You reached level ${after.level}.")
            } else if (unlocked != null) {
                feedback.send(current.eventId, FeedbackEvent.Achievement)
                notice("Achievement earned · ${unlocked.first.title}")
            }
        }
    }

    fun navigate(destination: Page) {
        if (busy || page == destination) return
        page = destination
        feedback.send(null, FeedbackEvent.Next)
    }

    fun advance() {
        if (busy || card?.saved != true) return
        val id = card!!.eventId
        queue = queue.drop(1)
        card = queue.firstOrNull()?.let(::Card)
        if (card == null) {
            page = Page.Summary
            feedback.send(id, FeedbackEvent.Complete)
        } else feedback.send(id, FeedbackEvent.Next)
    }

    fun retryUnaided() {
        val current = card ?: return
        if (!busy && current.saved && !current.rehearsal) card = Card(current.item, rehearsal = true)
    }

    fun leaveStudy() {
        if (busy) return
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
    LaunchedEffect(controller, lifecycle, view) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // A resumed screen owns its samples. Backgrounding releases them and drops pending cues.
            val player = FeedbackPlayer(view.context)
            try {
                controller.feedback.events.collect { event ->
                    player.play(event, view, if (controller.soundEnabled) controller.soundVolume else 0f,
                        controller.library?.settings?.haptics == true)
                }
            } finally {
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
        if (controller.library == null) controller.reload()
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
