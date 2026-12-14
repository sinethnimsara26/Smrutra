package com.smrutra.app

import org.json.JSONObject

internal object Native {
    init { System.loadLibrary("smrutra_android") }

    private external fun call(op: Int, input: ByteArray): ByteArray?

    private fun invoke(op: Int, bytes: ByteArray): ByteArray {
        val response = checkNotNull(call(op, bytes)) { "Native scheduler returned no response." }
        check(response.isNotEmpty()) { "Native scheduler returned an empty response." }
        if (response[0].toInt() != 0) error(response.decodeToString(1))
        return response.copyOfRange(1, response.size)
    }

    private fun json(op: Int, value: JSONObject) = JSONObject(invoke(op, value.toString().encodeToByteArray()).decodeToString())

    fun unpack(bytes: ByteArray) = JSONObject(invoke(0, bytes).decodeToString())
    fun merge(current: JSONObject?, incoming: JSONObject) = json(
        1, JSONObject().put("current", current ?: JSONObject.NULL).put("incoming", incoming)
    )

    fun question(content: JSONObject, id: String, hint: Boolean, answer: String? = null) = json(
        2, JSONObject().put("content", content).put("item_id", id).put("hint", hint)
            .put("answer", answer ?: JSONObject.NULL)
    )

    fun checkExercise(content: JSONObject, itemId: String, exerciseId: String, answer: String) =
        json(6, JSONObject().put("content", content).put("item_id", itemId)
            .put("exercise_id", exerciseId).put("answer", answer)).getBoolean("correct")

    fun review(request: JSONObject) = json(3, request)
    fun export(snapshot: JSONObject) = invoke(4, snapshot.toString().encodeToByteArray())
    fun restore(bytes: ByteArray) = JSONObject(invoke(5, bytes).decodeToString())
}
