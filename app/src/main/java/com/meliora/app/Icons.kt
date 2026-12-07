package com.meliora.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class Ic {
    Down, Up, Back, Play, Pause, Prev, Next, Shuffle, Repeat, RepeatOne, Plus, Check, Trash, Close, More,
    PlaylistAdd, Reorder, Queue, Timer, Heart, HeartFill, Home, Library, Search, Gear, Note, Arrow
}

private fun poly(vararg p: Float): Path = Path().apply {
    moveTo(p[0], p[1])
    var i = 2
    while (i < p.size) { lineTo(p[i], p[i + 1]); i += 2 }
}

@Composable
fun Ico(k: Ic, sz: Dp = 24.dp, color: Color = Fg) {
    Canvas(Modifier.size(sz)) {
        val st = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val sc = this.size.width / 24f
        scale(sc, Offset.Zero) {
            fun line(vararg p: Float) = drawPath(poly(*p), color, style = st)
            fun solid(vararg p: Float) { val pa = poly(*p); pa.close(); drawPath(pa, color); drawPath(pa, color, style = st) }
            fun bar(x: Float, y: Float, w: Float, h: Float) = drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(1.3f))
            when (k) {
                Ic.Down -> line(6f, 9f, 12f, 15f, 18f, 9f)
                Ic.Up -> line(6f, 15f, 12f, 9f, 18f, 15f)
                Ic.Back -> line(15f, 5f, 8f, 12f, 15f, 19f)
                Ic.Arrow -> { line(5f, 12f, 19f, 12f); line(13f, 6f, 19f, 12f, 13f, 18f) }
                Ic.Play -> solid(8f, 5f, 19f, 12f, 8f, 19f)
                Ic.Pause -> { bar(6f, 5f, 4f, 14f); bar(14f, 5f, 4f, 14f) }
                Ic.Prev -> { bar(5f, 5f, 2.5f, 14f); solid(19f, 5.5f, 9.5f, 12f, 19f, 18.5f) }
                Ic.Next -> { bar(16.5f, 5f, 2.5f, 14f); solid(5f, 5.5f, 14.5f, 12f, 5f, 18.5f) }
                Ic.Shuffle -> {
                    line(3f, 7f, 7f, 7f, 17f, 17f, 20f, 17f)
                    line(3f, 17f, 7f, 17f, 10f, 14f)
                    line(14f, 10f, 17f, 7f, 20f, 7f)
                    line(17f, 4f, 20f, 7f, 17f, 10f)
                    line(17f, 14f, 20f, 17f, 17f, 20f)
                }
                Ic.Repeat, Ic.RepeatOne -> {
                    line(4f, 11f, 4f, 8f, 7f, 5f, 19f, 5f)
                    line(16f, 2f, 19f, 5f, 16f, 8f)
                    line(20f, 13f, 20f, 16f, 17f, 19f, 5f, 19f)
                    line(8f, 22f, 5f, 19f, 8f, 16f)
                    if (k == Ic.RepeatOne) line(10.5f, 10f, 12.5f, 9f, 12.5f, 15f)
                }
                Ic.Plus -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
                Ic.Check -> line(5f, 12.5f, 10f, 17.5f, 19f, 7f)
                Ic.Close -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
                Ic.Trash -> { line(4f, 7f, 20f, 7f); line(9f, 7f, 9f, 4f, 15f, 4f, 15f, 7f); line(6f, 7f, 7f, 20f, 17f, 20f, 18f, 7f) }
                Ic.More -> { drawCircle(color, 2f, Offset(12f, 5f)); drawCircle(color, 2f, Offset(12f, 12f)); drawCircle(color, 2f, Offset(12f, 19f)) }
                Ic.PlaylistAdd -> { line(3f, 6f, 14f, 6f); line(3f, 12f, 14f, 12f); line(3f, 18f, 10f, 18f); line(17f, 13f, 17f, 21f); line(13f, 17f, 21f, 17f) }
                Ic.Reorder -> { line(5f, 7f, 19f, 7f); line(5f, 12f, 19f, 12f); line(5f, 17f, 19f, 17f) }
                Ic.Queue -> { line(3f, 6f, 14f, 6f); line(3f, 12f, 14f, 12f); line(3f, 18f, 10f, 18f); solid(15f, 13f, 21f, 16.5f, 15f, 20f) }
                Ic.Timer -> { drawCircle(color, 8f, Offset(12f, 13f), style = st); line(12f, 8.5f, 12f, 13f, 15f, 15f); line(9.5f, 2.5f, 14.5f, 2.5f) }
                Ic.Heart, Ic.HeartFill -> {
                    val hp = Path().apply {
                        moveTo(12f, 21f)
                        cubicTo(12f, 21f, 3f, 14.5f, 3f, 8.8f)
                        cubicTo(3f, 6f, 5.2f, 4f, 7.8f, 4f)
                        cubicTo(9.6f, 4f, 11.2f, 5f, 12f, 6.4f)
                        cubicTo(12.8f, 5f, 14.4f, 4f, 16.2f, 4f)
                        cubicTo(18.8f, 4f, 21f, 6f, 21f, 8.8f)
                        cubicTo(21f, 14.5f, 12f, 21f, 12f, 21f)
                        close()
                    }
                    if (k == Ic.HeartFill) drawPath(hp, color) else drawPath(hp, color, style = st)
                }
                Ic.Home -> { line(4.5f, 11f, 12f, 4.5f, 19.5f, 11f); line(6.5f, 10f, 6.5f, 19.5f, 17.5f, 19.5f, 17.5f, 10f); line(10f, 19.5f, 10f, 14f, 14f, 14f, 14f, 19.5f) }
                Ic.Library -> { drawRoundRect(color, Offset(4f, 8f), Size(16f, 12f), CornerRadius(3f), style = st); line(7f, 4.5f, 17f, 4.5f) }
                Ic.Search -> { drawCircle(color, 6.5f, Offset(11f, 11f), style = st); line(16f, 16f, 20.5f, 20.5f) }
                Ic.Gear -> {
                    drawCircle(color, 3f, Offset(12f, 12f), style = st)
                    drawCircle(color, 6.8f, Offset(12f, 12f), style = st)
                    for (a in 0 until 8) {
                        val t = (a * PI / 4).toFloat()
                        line(12f + cos(t) * 8.8f, 12f + sin(t) * 8.8f, 12f + cos(t) * 10.8f, 12f + sin(t) * 10.8f)
                    }
                }
                Ic.Note -> { drawCircle(color, 3.2f, Offset(8.5f, 17.5f)); line(11.7f, 17.5f, 11.7f, 5f, 18f, 7.5f) }
            }
        }
    }
}
