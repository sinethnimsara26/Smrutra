package com.smrutra.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*

// Landmarks on the ready pose, normalized to a 400-unit square.
// Keep the lashes local to the two eyes instead of moving the entire face.
internal data class EyePair(val left: Offset, val right: Offset)
internal fun eyesFor(look: String): EyePair {
    fun pair(x: Int, y: Int, u: Int, v: Int) =
        EyePair(Offset(x.toFloat(),y.toFloat()),Offset(u.toFloat(),v.toFloat()))
    return when(look) {
        "cobalt" -> pair(177,129,228,111)
        "beach","coral","crop","v-neck" -> pair(185,137,240,120)
        "day1","day2","day3","day4" -> pair(192,95,240,83)
        "day5" -> pair(189,91,233,80)
        "day6" -> pair(186,90,231,80)
        "day7" -> pair(185,90,230,80)
        else -> error("Unmapped expression")
    }
}

internal fun DrawScope.blink(eyes: EyePair, weekday: Boolean, phase: Float) {
    if (phase <= 0f) return
    val angle = if (weekday) -14f else -18f
    val unit = size.width / 400f
    scale(unit,unit,Offset.Zero) {
        fun lid(center: Offset, outer: Float) {
            translate(center.x, center.y) {
                rotate(angle,Offset.Zero) {
                    val w = if (outer < 0) 16f else 14.5f
                    val y = -14f + 18f * phase
                    val skin = if (weekday) Color(0xFFFFC4A8) else Color(0xFFF9BFA4)
                    val contour = Path().apply {
                        moveTo(-w,-1f)
                        cubicTo(-w,-19f,w,-21f,w,0f)
                        cubicTo(w,18f,-w,18f,-w,-1f)
                        close()
                    }
                    clipPath(contour) {
                        drawRect(skin,Offset(-20f,-20f),androidx.compose.ui.geometry.Size(40f,y+22f))
                        drawRect(skin,Offset(-20f,14f-13f*phase),androidx.compose.ui.geometry.Size(40f,16f))
                    }
                    val lash = Path().apply {
                        moveTo(-w*outer,y-1f)
                        quadraticTo(0f,y+6f*phase,(w+1f)*outer,y-5f)
                        quadraticTo(w*outer,y+1f,(w-4f)*outer,y+1f)
                        quadraticTo(0f,y+7f*phase,-w*outer,y-1f)
                    }
                    drawPath(lash,Color(0xFF45262B),alpha=phase)
                }
            }
        }
        lid(eyes.left,-1f)
        lid(eyes.right,1f)
    }
}
