package org.decodethefuture.osada.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.decodethefuture.osada.game.R
import org.decodethefuture.osada.game.state.Resource

object Ui {
    val Panel = Color(0xF01A1D2B)
    val PanelSolid = Color(0xFF1A1D2B)
    val Card = Color(0xFF242839)
    val Chip = Color(0xFF2B2F42)
    val Line = Color(0x1FFFFFFF)
    val Lavender = Color(0xFF8E8CF5)
    val LavenderLight = Color(0xFFB5B3FF)
    val LavenderDeep = Color(0xFF6E6BE6)
    val Teal = Color(0xFF3ED6BC)
    val TealDeep = Color(0xFF1FA894)
    val Text = Color(0xFFF4F5FA)
    val TextDim = Color(0xFF9CA2B8)
    val Ink = Color(0xFF181B29)
    val Good = Color(0xFF4FD8A6)
    val Warn = Color(0xFFF2A25C)
    val Danger = Color(0xFFF2716A)

    val Manrope = FontFamily(
        Font(R.font.manrope_500, FontWeight.Medium),
        Font(R.font.manrope_600, FontWeight.SemiBold),
        Font(R.font.manrope_700, FontWeight.Bold),
        Font(R.font.manrope_800, FontWeight.ExtraBold),
    )
}

@Composable
fun ResourceIcon(r: Resource, size: Dp) = when (r) {
    Resource.POINTS -> FootstepsIcon(size)
    Resource.WOOD -> LogIcon(size)
    Resource.STONE -> StoneIcon(size)
    Resource.CRYSTAL -> CrystalIcon(size)
}

@Composable
fun FootstepsIcon(size: Dp, color: Color = Ui.LavenderLight) {
    Canvas(Modifier.size(size)) { footsteps(color) }
}

private fun DrawScope.footsteps(color: Color) {
    val w = this.size.width; val h = this.size.height
    fun foot(cx: Float, cy: Float, angle: Float) {
        rotate(angle, Offset(cx, cy)) {
            drawOval(color, Offset(cx - w * 0.12f, cy - h * 0.06f), Size(w * 0.24f, h * 0.34f))
            drawOval(color, Offset(cx - w * 0.1f, cy + h * 0.3f), Size(w * 0.2f, h * 0.13f))
        }
    }
    foot(w * 0.32f, h * 0.36f, -12f)
    foot(w * 0.7f, h * 0.18f, 12f)
}

@Composable
fun LogIcon(size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val top = h * 0.3f; val bot = h * 0.72f
        drawRoundRect(Color(0xFFB4703A), Offset(w * 0.06f, top), Size(w * 0.72f, bot - top), CornerRadius(h * 0.2f))
        drawLine(Color(0xFF8C5226), Offset(w * 0.18f, top + (bot - top) * 0.35f), Offset(w * 0.6f, top + (bot - top) * 0.35f), strokeWidth = h * 0.05f, cap = StrokeCap.Round)
        drawLine(Color(0xFF8C5226), Offset(w * 0.28f, top + (bot - top) * 0.7f), Offset(w * 0.55f, top + (bot - top) * 0.7f), strokeWidth = h * 0.05f, cap = StrokeCap.Round)
        val ew = w * 0.3f
        drawOval(Color(0xFFE9BE82), Offset(w * 0.78f - ew / 2, top), Size(ew, bot - top))
        drawOval(Color(0xFFB4703A), Offset(w * 0.78f - ew / 2, top), Size(ew, bot - top), style = Stroke(h * 0.06f))
        drawOval(Color(0xFFC88E55), Offset(w * 0.78f - ew * 0.18f, top + (bot - top) * 0.32f), Size(ew * 0.36f, (bot - top) * 0.36f))
    }
}

@Composable
fun StoneIcon(size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val body = Path().apply {
            moveTo(w * 0.12f, h * 0.68f)
            lineTo(w * 0.22f, h * 0.36f)
            lineTo(w * 0.5f, h * 0.22f)
            lineTo(w * 0.8f, h * 0.34f)
            lineTo(w * 0.92f, h * 0.66f)
            lineTo(w * 0.72f, h * 0.8f)
            lineTo(w * 0.3f, h * 0.8f)
            close()
        }
        drawPath(body, Color(0xFF9AA1AD))
        val topFacet = Path().apply {
            moveTo(w * 0.22f, h * 0.36f)
            lineTo(w * 0.5f, h * 0.22f)
            lineTo(w * 0.8f, h * 0.34f)
            lineTo(w * 0.62f, h * 0.5f)
            lineTo(w * 0.34f, h * 0.5f)
            close()
        }
        drawPath(topFacet, Color(0xFFCDD2DA))
    }
}

@Composable
fun CrystalIcon(size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val outline = Path().apply {
            moveTo(w * 0.3f, h * 0.14f); lineTo(w * 0.7f, h * 0.14f); lineTo(w * 0.9f, h * 0.38f)
            lineTo(w * 0.5f, h * 0.9f); lineTo(w * 0.1f, h * 0.38f); close()
        }
        drawPath(outline, Color(0xFF3CC4E6))
        val light = Path().apply {
            moveTo(w * 0.3f, h * 0.14f); lineTo(w * 0.5f, h * 0.38f); lineTo(w * 0.5f, h * 0.9f); lineTo(w * 0.1f, h * 0.38f); close()
        }
        drawPath(light, Color(0xFF7FE3F7))
        val top = Path().apply {
            moveTo(w * 0.3f, h * 0.14f); lineTo(w * 0.7f, h * 0.14f); lineTo(w * 0.9f, h * 0.38f); lineTo(w * 0.1f, h * 0.38f); close()
        }
        drawPath(top, Color(0xFFB8F2FC))
    }
}

@Composable
fun HammerIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        rotate(-40f, Offset(w * 0.5f, h * 0.5f)) {
            drawRoundRect(color, Offset(w * 0.44f, h * 0.3f), Size(w * 0.13f, h * 0.66f), CornerRadius(w * 0.05f))
            drawRoundRect(color, Offset(w * 0.2f, h * 0.08f), Size(w * 0.6f, h * 0.26f), CornerRadius(w * 0.06f))
        }
    }
}

@Composable
fun Chevron(size: Dp, color: Color, up: Boolean) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val p = Path().apply {
            if (up) {
                moveTo(w * 0.22f, h * 0.62f); lineTo(w * 0.5f, h * 0.36f); lineTo(w * 0.78f, h * 0.62f)
            } else {
                moveTo(w * 0.22f, h * 0.4f); lineTo(w * 0.5f, h * 0.66f); lineTo(w * 0.78f, h * 0.4f)
            }
        }
        drawPath(p, color, style = Stroke(w * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** The player's face on green, as in the top bar of the mockup. */
@Composable
fun Avatar(size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFF6CC35A), Color(0xFF4E9F45))),
            cornerRadius = CornerRadius(w * 0.24f),
        )
        // Shirt.
        drawRoundRect(Ui.Lavender, Offset(w * 0.2f, h * 0.78f), Size(w * 0.6f, h * 0.4f), CornerRadius(w * 0.18f))
        // Face.
        drawOval(Color(0xFFF1C29A), Offset(w * 0.26f, h * 0.24f), Size(w * 0.48f, h * 0.5f))
        // Hair.
        val hair = Path().apply {
            moveTo(w * 0.24f, h * 0.48f)
            cubicTo(w * 0.2f, h * 0.14f, w * 0.8f, h * 0.1f, w * 0.77f, h * 0.48f)
            cubicTo(w * 0.7f, h * 0.34f, w * 0.45f, h * 0.36f, w * 0.38f, h * 0.3f)
            cubicTo(w * 0.34f, h * 0.38f, w * 0.3f, h * 0.42f, w * 0.24f, h * 0.48f)
            close()
        }
        drawPath(hair, Color(0xFF5B3620))
        drawCircle(Color(0xFF2A2A33), w * 0.035f, Offset(w * 0.41f, h * 0.5f))
        drawCircle(Color(0xFF2A2A33), w * 0.035f, Offset(w * 0.59f, h * 0.5f))
        val smile = Path().apply {
            moveTo(w * 0.43f, h * 0.6f); quadraticTo(w * 0.5f, h * 0.66f, w * 0.57f, h * 0.6f)
        }
        drawPath(smile, Color(0xFFB0705A), style = Stroke(w * 0.03f, cap = StrokeCap.Round))
    }
}
