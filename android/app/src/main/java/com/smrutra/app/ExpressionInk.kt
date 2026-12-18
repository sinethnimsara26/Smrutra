package com.smrutra.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate

// The five special sheets lost low-contrast lines in several poses. Landmarks
// are local to the artwork, independent of display density and portrait size.
internal data class Lip(val center: Offset, val width: Float, val curve: Float, val open: Float)
internal fun lip(look: String, pose: String): Lip? {
    if (look.startsWith("day")) return null
    val cobalt = look == "cobalt"
    return when (pose) {
        "ready" -> Lip(if (cobalt) Offset(208f,162f) else Offset(222f,165f), 31f, 7f, 7f)
        "again" -> Lip(if (cobalt) Offset(198f,161f) else Offset(222f,163f), 24f, -3f, 1.6f)
        "hard" -> Lip(if (cobalt) Offset(232f,161f) else Offset(216f,165f), 24f, 3f, 1f)
        "think" -> Lip(if (cobalt) Offset(235f,158f) else Offset(236f,164f), 13f, 2f, 6f)
        else -> null // Keep original open-mouth laughter and approval.
    }
}

internal fun DrawScope.expression(look: String, edge: String, weight: Float) {
    val base = lip(look,"ready") ?: return
    val other = lip(look,edge)
    val opacity = if (other == null) ((.56f-weight)/.17f).coerceAtLeast(0f) else 1f
    if (opacity == 0f) return
    val end = other ?: base
    val anchor = if (other == null && look == "cobalt")
        lerp(base.center,Offset(219f,163f),weight) else lerp(base.center,end.center,weight)
    val w = (base.width + (end.width-base.width)*weight)*.5f
    val curve = base.curve + (end.curve-base.curve)*weight
    val h = base.open + (end.open-base.open)*weight
    val unit = size.width/400f
    scale(unit,unit,Offset.Zero) {
        translate(anchor.x,anchor.y) {
            rotate(-16f,Offset.Zero) {
                val ink = Color(0xFF712F36)
                val mouth = Path().apply {
                    moveTo(-w,-curve*.5f)
                    quadraticTo(0f,curve*.5f-2.6f,w,-curve*.5f)
                    cubicTo(w*.63f,curve*.5f+h+1f,-w*.65f,curve*.5f+h+1f,-w,-curve*.5f)
                    close()
                }
                drawPath(mouth,ink,opacity)
                if (h > 3f) {
                    val tint = Path().apply {
                        moveTo(-w*.54f,curve*.25f+h*.42f)
                        quadraticTo(0f,curve*.25f-h*.06f,w*.54f,curve*.25f+h*.42f)
                        quadraticTo(0f,curve*.25f+h*1.15f,-w*.54f,curve*.25f+h*.42f)
                    }
                    drawPath(tint,Color(0xffff9390),opacity)
                }
            }
        }
    }
}
