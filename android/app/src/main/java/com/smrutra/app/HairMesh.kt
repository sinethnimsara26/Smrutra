package com.smrutra.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.sin

// Only the outer curls move. Keep the eyes, neck, hands and torso pinned.
internal class HairMesh(private val weekday: Boolean) {
    private val vertices = FloatArray(21 * 21 * 2)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    fun draw(canvas: Canvas, bitmap: Bitmap, side: Float, phase: Float) {
        var k = 0
        for (row in 0..20) {
            val y = row / 20f
            val left = sin(phase - 3f*y)
            val right = sin(phase - 3f*y + .74f)
            for (col in 0..20) {
                val x = col / 20f
                val outer = ((abs(x-.5f)-.19f)*8f).coerceIn(0f,1f)
                val fall = ((y-.18f)*3.5f).coerceIn(0f,1f)
                val pin = (((if (weekday) .72f else .96f)-y)*5f).coerceIn(0f,1f)
                val sway = outer*fall*pin*(if (x < .5f) left else right)
                vertices[k++] = side*(x + .019f*sway)
                vertices[k++] = side*(y + .006f*sway)
            }
        }
        canvas.drawBitmapMesh(bitmap,20,20,vertices,0,null,0,paint)
    }
}
