package com.smrutra.app

internal enum class Gesture { Rest, OpenPalm, Point, PalmUp, Nod, Chin, Wave, HandsTogether }
internal data class ExpressionPreset(
    val id: String,
    val face: Expression,
    val gesture: Gesture,
    val context: String,
)
internal data class ExpressionAsset(
    val guideId: String,
    val presetId: String,
    val revision: Int,
    val variant: String,
    val anchorX: Float,
    val anchorY: Float,
    val path: String,
    val sha256: String,
    val provenance: String,
    val accessibilityText: String? = null,
)

internal object Expressions {
    val pilot = listOf(
        ExpressionPreset("neutral", Expression.Ready, Gesture.Rest, "Available"),
        ExpressionPreset("correct", Expression.Happy, Gesture.Nod, "Unaided recall"),
        ExpressionPreset("assisted", Expression.Happy, Gesture.OpenPalm, "Recall with support"),
        ExpressionPreset("try_again", Expression.Encouraging, Gesture.PalmUp, "Correction"),
        ExpressionPreset("hint", Expression.Ready, Gesture.Point, "Clue"),
        ExpressionPreset("reflect", Expression.Ready, Gesture.Chin, "Consider the context"),
        ExpressionPreset("greeting", Expression.Happy, Gesture.Wave, "Welcome"),
        ExpressionPreset("celebrate", Expression.Happy, Gesture.HandsTogether, "Milestone"),
    ).associateBy(ExpressionPreset::id)

    private val taxonomy = mapOf(
        "face" to "neutral smile laughter pride excitement affection shy surprised confused skeptical thinking frustrated sad angry embarrassed relieved worried determined apologetic sleepy curious disappointed annoyed delighted",
        "gesture" to "point wave shrug thumbs_up palm_open chin_rest arms_crossed facepalm mouth_cover hands_hips count_one count_two hands_clasped rub_neck beckon finger_lips palm_stop high_five hand_heart slow_clap fist_pump offer_book hold_cup finger_quote",
        "pose" to "stand sit_stool sit_floor lean_wall lean_forward turn_away kneel stretch step_back walk pause_run carry_bag read_desk bend_search crouch turn_toward",
        "relationship" to "welcome reunion farewell apology forgiveness disagreement disbelief reassurance teasing compliment shared_laughter awkward_pause private_confession concern boundary respect",
        "study" to "correct assisted try_again hint reflect focused stuck retry compare example showcase milestone",
        "dialogue" to "listen_attentive listen_distracted interrupt begin_sentence ask clarify emphasis whisper explain agree disagree repeat",
    )
    val plannedIds = taxonomy.flatMap { (category, ids) -> ids.split(' ').map { "$category.$it" } }.toSet()

    fun resolve(id: String) = pilot[id] ?: pilot.getValue("neutral")
    fun authored(id: String): ExpressionPreset = if (id in plannedIds) resolve("neutral").copy(id = id) else resolve(id)

    fun forFeedback(event: FeedbackEvent) = resolve(when (event) {
        FeedbackEvent.Correct -> "correct"
        FeedbackEvent.Assisted -> "assisted"
        FeedbackEvent.Missed -> "try_again"
        FeedbackEvent.Hint -> "hint"
        FeedbackEvent.Next -> "neutral"
        FeedbackEvent.Complete, FeedbackEvent.Achievement -> "celebrate"
        FeedbackEvent.Preview -> "correct"
    })

    fun validateAssets(assets: List<ExpressionAsset>): Boolean {
        val validGuides = guides.map(Guide::id).toSet()
        val keys = assets.map { Triple(it.guideId, it.presetId, it.variant) }
        return keys.size == keys.toSet().size && assets.all {
            it.guideId in validGuides && (it.presetId in pilot || it.presetId in plannedIds) &&
                it.revision > 0 && it.variant.isNotBlank() && it.anchorX in 0f..1f && it.anchorY in 0f..1f &&
                it.path.startsWith("characters/") && it.path.split('/').none { part -> part in setOf("", ".", "..") } &&
                '\\' !in it.path && ':' !in it.path && it.sha256.matches(Regex("[a-f0-9]{64}")) &&
                it.provenance.isNotBlank()
        }
    }
}
