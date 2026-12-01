package com.example.ui.icons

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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.EmaaIconType
import com.example.ui.theme.LocalLiquidColors

/**
 * Custom rounded-line icon set drawn in code on a 24dp virtual grid
 * with 1.75dp stroke weight, rounded caps/joins, and soft Liquid Glass gradient accents.
 */
@Composable
fun EmaaIcon(
    type: EmaaIconType,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color? = null,
    useGradientAccent: Boolean = false,
    strokeWidthDp: Float = 1.75f,
    contentDescription: String? = null
) {
    val liquid = LocalLiquidColors.current
    val resolvedTint = tint ?: liquid.textPrimary
    val accentBrush = Brush.linearGradient(
        listOf(liquid.accentSecondary, liquid.accentPrimary, liquid.accentViolet)
    )
    val brush = if (useGradientAccent) accentBrush else Brush.linearGradient(listOf(resolvedTint, resolvedTint))

    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .size(size)
            .then(semanticsModifier)
    ) {
        val u = this.size.minDimension / 24f
        val stroke = Stroke(
            width = strokeWidthDp * u,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        drawEmaaIcon(type, u, stroke, brush, resolvedTint, liquid.accentSecondary, liquid.accentViolet)
    }
}

private fun DrawScope.drawEmaaIcon(
    type: EmaaIconType,
    u: Float,
    stroke: Stroke,
    brush: Brush,
    solid: Color,
    cyan: Color,
    violet: Color
) {
    fun p(x: Float, y: Float) = Offset(x * u, y * u)

    when (type) {
        EmaaIconType.APP_EMBLEM -> {
            // Stylized open hand with subtle neon wave arc
            drawArc(
                brush = Brush.linearGradient(listOf(cyan, violet)),
                startAngle = 210f,
                sweepAngle = 120f,
                useCenter = false,
                topLeft = p(3f, 2f),
                size = Size(18f * u, 10f * u),
                style = stroke
            )
            drawHandPalmPath(u, stroke, brush, offsetY = 2.5f)
        }

        EmaaIconType.POWER -> {
            drawArc(
                brush = brush,
                startAngle = -55f,
                sweepAngle = 290f,
                useCenter = false,
                topLeft = p(4f, 4.5f),
                size = Size(16f * u, 16f * u),
                style = stroke
            )
            drawLine(brush, p(12f, 3f), p(12f, 11.5f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.PAUSE -> {
            drawRoundRect(brush, p(6f, 5f), Size(4f * u, 14f * u), CornerRadius(1.8f * u), style = stroke)
            drawRoundRect(brush, p(14f, 5f), Size(4f * u, 14f * u), CornerRadius(1.8f * u), style = stroke)
        }

        EmaaIconType.PLAY -> {
            val path = Path().apply {
                moveTo(7.5f * u, 5.2f * u)
                lineTo(18.5f * u, 12f * u)
                lineTo(7.5f * u, 18.8f * u)
                close()
            }
            drawPath(path, brush, style = stroke)
        }

        EmaaIconType.PLAY_PAUSE -> {
            val tri = Path().apply {
                moveTo(4.2f * u, 6.2f * u)
                lineTo(12.2f * u, 12f * u)
                lineTo(4.2f * u, 17.8f * u)
                close()
            }
            drawPath(tri, brush, style = stroke)
            drawLine(brush, p(15.5f, 6.2f), p(15.5f, 17.8f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(19.5f, 6.2f), p(19.5f, 17.8f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.CHECK -> {
            val path = Path().apply {
                moveTo(4.8f * u, 12.6f * u)
                lineTo(9.6f * u, 17.4f * u)
                lineTo(19.4f * u, 6.8f * u)
            }
            drawPath(path, brush, style = stroke)
        }

        EmaaIconType.CLOSE -> {
            drawLine(brush, p(6f, 6f), p(18f, 18f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(18f, 6f), p(6f, 18f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.PLUS -> {
            drawLine(brush, p(12f, 5f), p(12f, 19f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(5f, 12f), p(19f, 12f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.CHEVRON -> {
            val path = Path().apply {
                moveTo(14.5f * u, 6.5f * u)
                lineTo(9f * u, 12f * u)
                lineTo(14.5f * u, 17.5f * u)
            }
            drawPath(path, brush, style = stroke)
        }

        EmaaIconType.SHIELD -> {
            val path = Path().apply {
                moveTo(12f * u, 3f * u)
                lineTo(19f * u, 6f * u)
                lineTo(19f * u, 12f * u)
                cubicTo(19f * u, 16.5f * u, 15.8f * u, 19.8f * u, 12f * u, 21f * u)
                cubicTo(8.2f * u, 19.8f * u, 5f * u, 16.5f * u, 5f * u, 12f * u)
                lineTo(5f * u, 6f * u)
                close()
            }
            drawPath(path, brush, style = stroke)
            val check = Path().apply {
                moveTo(9f * u, 12.2f * u)
                lineTo(11.2f * u, 14.4f * u)
                lineTo(15.4f * u, 9.8f * u)
            }
            drawPath(check, brush, style = stroke)
        }

        EmaaIconType.WARNING -> {
            val tri = Path().apply {
                moveTo(12f * u, 3.6f * u)
                lineTo(20.6f * u, 19.2f * u)
                lineTo(3.4f * u, 19.2f * u)
                close()
            }
            drawPath(tri, brush, style = stroke)
            drawLine(brush, p(12f, 9.5f), p(12f, 14f), stroke.width, StrokeCap.Round)
            drawCircle(solid, 0.95f * u, p(12f, 16.7f))
        }

        EmaaIconType.SPARKLES -> {
            val star = Path().apply {
                moveTo(12f * u, 3f * u)
                quadraticTo(12.8f * u, 11.2f * u, 21f * u, 12f * u)
                quadraticTo(12.8f * u, 12.8f * u, 12f * u, 21f * u)
                quadraticTo(11.2f * u, 12.8f * u, 3f * u, 12f * u)
                quadraticTo(11.2f * u, 11.2f * u, 12f * u, 3f * u)
                close()
            }
            drawPath(star, brush, style = stroke)
        }

        EmaaIconType.PALM_SWIPE_UP -> {
            drawHandPalmPath(u, stroke, brush, offsetY = 2.6f)
            val arrow = Path().apply {
                moveTo(8.5f * u, 5.2f * u)
                lineTo(12f * u, 2.2f * u)
                lineTo(15.5f * u, 5.2f * u)
            }
            drawPath(arrow, Brush.linearGradient(listOf(cyan, violet)), style = stroke)
        }

        EmaaIconType.PALM_SWIPE_DOWN -> {
            drawHandPalmPath(u, stroke, brush, offsetY = -1.6f)
            val arrow = Path().apply {
                moveTo(8.5f * u, 18.8f * u)
                lineTo(12f * u, 21.8f * u)
                lineTo(15.5f * u, 18.8f * u)
            }
            drawPath(arrow, Brush.linearGradient(listOf(cyan, violet)), style = stroke)
        }

        EmaaIconType.HAND_GENERIC -> {
            drawHandPalmPath(u, stroke, brush, offsetY = 0.5f)
        }

        EmaaIconType.THUMB_UP -> {
            val path = Path().apply {
                moveTo(7f * u, 11f * u)
                lineTo(10.8f * u, 4.5f * u)
                cubicTo(11.6f * u, 3.2f * u, 13.6f * u, 3.8f * u, 13.4f * u, 5.5f * u)
                lineTo(12.8f * u, 9.5f * u)
                lineTo(18.2f * u, 9.5f * u)
                cubicTo(19.6f * u, 9.5f * u, 20.4f * u, 10.8f * u, 20f * u, 12.2f * u)
                lineTo(18.8f * u, 17.6f * u)
                cubicTo(18.5f * u, 19f * u, 17.4f * u, 19.8f * u, 16f * u, 19.8f * u)
                lineTo(7f * u, 19.8f * u)
                close()
            }
            drawPath(path, brush, style = stroke)
            drawRoundRect(brush, p(3.5f, 10.8f), Size(3.5f * u, 9f * u), CornerRadius(1.2f * u), style = stroke)
        }

        EmaaIconType.THUMB_DOWN -> {
            val path = Path().apply {
                moveTo(7f * u, 13f * u)
                lineTo(10.8f * u, 19.5f * u)
                cubicTo(11.6f * u, 20.8f * u, 13.6f * u, 20.2f * u, 13.4f * u, 18.5f * u)
                lineTo(12.8f * u, 14.5f * u)
                lineTo(18.2f * u, 14.5f * u)
                cubicTo(19.6f * u, 14.5f * u, 20.4f * u, 13.2f * u, 20f * u, 11.8f * u)
                lineTo(18.8f * u, 6.4f * u)
                cubicTo(18.5f * u, 5f * u, 17.4f * u, 4.2f * u, 16f * u, 4.2f * u)
                lineTo(7f * u, 4.2f * u)
                close()
            }
            drawPath(path, brush, style = stroke)
            drawRoundRect(brush, p(3.5f, 4.2f), Size(3.5f * u, 9f * u), CornerRadius(1.2f * u), style = stroke)
        }

        EmaaIconType.CLOSED_FIST -> {
            drawRoundRect(brush, p(5f, 7f), Size(14f * u, 12.5f * u), CornerRadius(5f * u), style = stroke)
            drawLine(brush, p(8.5f, 7f), p(8.5f, 11.5f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(12f, 7f), p(12f, 11.8f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(15.5f, 7f), p(15.5f, 11.5f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(7.5f, 13.5f), p(14.5f, 13.5f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.VICTORY -> {
            drawLine(brush, p(9.5f, 12.5f), p(7f, 4f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(13.5f, 12.5f), p(16f, 4f), stroke.width, StrokeCap.Round)
            drawRoundRect(brush, p(6.8f, 12f), Size(10.6f * u, 8.2f * u), CornerRadius(4.2f * u), style = stroke)
        }

        EmaaIconType.ILOVEYOU -> {
            drawLine(brush, p(7.5f, 13.5f), p(4.2f, 10.2f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(9.5f, 12.2f), p(9.5f, 4.2f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(16.5f, 12.2f), p(16.5f, 5.2f), stroke.width, StrokeCap.Round)
            drawRoundRect(brush, p(7.2f, 12f), Size(10.5f * u, 8.2f * u), CornerRadius(4f * u), style = stroke)
        }

        EmaaIconType.POINTING_UP -> {
            drawLine(brush, p(12f, 12f), p(12f, 3.8f), stroke.width, StrokeCap.Round)
            drawRoundRect(brush, p(7.2f, 11.6f), Size(9.6f * u, 8.6f * u), CornerRadius(4.2f * u), style = stroke)
            drawArc(
                brush = Brush.linearGradient(listOf(cyan, violet)),
                startAngle = 215f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = p(7.5f, 2f),
                size = Size(9f * u, 6f * u),
                style = stroke
            )
        }

        EmaaIconType.FACE_GENERIC -> {
            drawCircle(brush, 8.6f * u, p(12f, 12f), style = stroke)
            drawCircle(solid, 1.0f * u, p(9f, 10.2f))
            drawCircle(solid, 1.0f * u, p(15f, 10.2f))
            drawArc(brush, 25f, 130f, false, p(8.5f, 11.8f), Size(7f * u, 5f * u), style = stroke)
        }

        EmaaIconType.EYE_BLINK -> {
            val upper = Path().apply {
                moveTo(3.5f * u, 12f * u)
                quadraticTo(12f * u, 5.5f * u, 20.5f * u, 12f * u)
                quadraticTo(12f * u, 18.5f * u, 3.5f * u, 12f * u)
            }
            drawPath(upper, brush, style = stroke)
            drawCircle(brush, 2.7f * u, p(12f, 12f), style = stroke)
        }

        EmaaIconType.DOUBLE_BLINK -> {
            drawArc(brush, 15f, 150f, false, p(4f, 5.5f), Size(16f * u, 7f * u), style = stroke)
            drawArc(brush, 15f, 150f, false, p(4f, 12f), Size(16f * u, 7f * u), style = stroke)
        }

        EmaaIconType.WINK -> {
            drawCircle(brush, 8.6f * u, p(12f, 12f), style = stroke)
            drawCircle(solid, 1.05f * u, p(9f, 10.2f))
            drawArc(brush, 200f, 140f, false, p(13.2f, 9.2f), Size(3.8f * u, 3f * u), style = stroke)
            drawArc(brush, 20f, 140f, false, p(8.6f, 12f), Size(6.8f * u, 4.6f * u), style = stroke)
        }

        EmaaIconType.MOUTH_OPEN -> {
            drawCircle(brush, 8.6f * u, p(12f, 12f), style = stroke)
            drawCircle(solid, 0.95f * u, p(9f, 9.8f))
            drawCircle(solid, 0.95f * u, p(15f, 9.8f))
            drawOval(brush, p(9.2f, 13.2f), Size(5.6f * u, 4.2f * u), style = stroke)
        }

        EmaaIconType.SMILE -> {
            drawCircle(brush, 8.6f * u, p(12f, 12f), style = stroke)
            drawArc(brush, 200f, 140f, false, p(7.4f, 9f), Size(3.2f * u, 2.5f * u), style = stroke)
            drawArc(brush, 200f, 140f, false, p(13.4f, 9f), Size(3.2f * u, 2.5f * u), style = stroke)
            drawArc(brush, 15f, 150f, false, p(7.8f, 11.4f), Size(8.4f * u, 5.4f * u), style = stroke)
        }

        EmaaIconType.EYEBROW_RAISE -> {
            drawCircle(brush, 8.6f * u, p(12f, 12.6f), style = stroke)
            drawArc(Brush.linearGradient(listOf(cyan, violet)), 200f, 140f, false, p(6.8f, 6.2f), Size(4.2f * u, 3f * u), style = stroke)
            drawArc(Brush.linearGradient(listOf(cyan, violet)), 200f, 140f, false, p(13f, 6.2f), Size(4.2f * u, 3f * u), style = stroke)
            drawCircle(solid, 1.0f * u, p(9f, 11.4f))
            drawCircle(solid, 1.0f * u, p(15f, 11.4f))
            drawLine(brush, p(9.5f, 16f), p(14.5f, 16f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.KISS -> {
            drawCircle(brush, 8.6f * u, p(12f, 12f), style = stroke)
            drawCircle(solid, 1.0f * u, p(9f, 10f))
            drawCircle(solid, 1.0f * u, p(15f, 10f))
            drawCircle(Brush.linearGradient(listOf(cyan, violet)), 1.9f * u, p(12f, 15.2f), style = stroke)
        }

        EmaaIconType.CHEEK_PUFF -> {
            drawOval(brush, p(3.2f, 4.5f), Size(17.6f * u, 15f * u), style = stroke)
            drawCircle(solid, 0.95f * u, p(9.2f, 10.2f))
            drawCircle(solid, 0.95f * u, p(14.8f, 10.2f))
            drawArc(brush, 110f, 140f, false, p(4.8f, 11.8f), Size(3.2f * u, 3.6f * u), style = stroke)
            drawArc(brush, -70f, 140f, false, p(16f, 11.8f), Size(3.2f * u, 3.6f * u), style = stroke)
            drawLine(brush, p(10.5f, 14.5f), p(13.5f, 14.5f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.TONGUE_OUT -> {
            drawCircle(brush, 8.6f * u, p(12f, 11.4f), style = stroke)
            drawCircle(solid, 0.95f * u, p(9f, 9.8f))
            drawCircle(solid, 0.95f * u, p(15f, 9.8f))
            drawLine(brush, p(8.5f, 14f), p(15.5f, 14f), stroke.width, StrokeCap.Round)
            drawArc(Brush.linearGradient(listOf(cyan, violet)), 0f, 180f, false, p(9.6f, 12.2f), Size(4.8f * u, 6.2f * u), style = stroke)
        }

        EmaaIconType.HEAD_TURN -> {
            drawCircle(brush, 6.2f * u, p(12f, 12f), style = stroke)
            drawArc(Brush.linearGradient(listOf(cyan, violet)), 140f, 80f, false, p(2.4f, 6f), Size(5f * u, 12f * u), style = stroke)
            drawArc(Brush.linearGradient(listOf(cyan, violet)), -40f, 80f, false, p(16.6f, 6f), Size(5f * u, 12f * u), style = stroke)
        }

        EmaaIconType.HEAD_NOD -> {
            drawCircle(brush, 6.2f * u, p(12f, 11f), style = stroke)
            val downArrow = Path().apply {
                moveTo(9f * u, 18.2f * u)
                lineTo(12f * u, 21f * u)
                lineTo(15f * u, 18.2f * u)
            }
            drawPath(downArrow, Brush.linearGradient(listOf(cyan, violet)), style = stroke)
        }

        EmaaIconType.FINGERS -> {
            drawLine(brush, p(7f, 16f), p(6f, 6.5f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(10.5f, 15.5f), p(10.5f, 4.2f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(14f, 15.5f), p(14.5f, 5.2f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(17.5f, 16.5f), p(19f, 8.8f), stroke.width, StrokeCap.Round)
            drawArc(Brush.linearGradient(listOf(cyan, violet)), 0f, 180f, false, p(6.5f, 14f), Size(11.5f * u, 6.2f * u), style = stroke)
        }

        EmaaIconType.ARM -> {
            val arm = Path().apply {
                moveTo(4.5f * u, 17.5f * u)
                lineTo(10.5f * u, 15.5f * u)
                lineTo(16.5f * u, 9.5f * u)
                lineTo(19.5f * u, 5.5f * u)
            }
            drawPath(arm, brush, style = stroke)
            drawCircle(Brush.linearGradient(listOf(cyan, violet)), 2.2f * u, p(10.5f, 15.5f), style = stroke)
            drawCircle(solid, 1.3f * u, p(19.5f, 5.5f))
        }

        EmaaIconType.SHOULDERS_TORSO -> {
            drawCircle(brush, 2.8f * u, p(12f, 5.5f), style = stroke)
            val shoulders = Path().apply {
                moveTo(4.5f * u, 13.5f * u)
                quadraticTo(12f * u, 9.2f * u, 19.5f * u, 13.5f * u)
            }
            drawPath(shoulders, Brush.linearGradient(listOf(cyan, violet)), style = stroke)
            drawLine(brush, p(7.5f, 12.2f), p(8.8f, 19.8f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(16.5f, 12.2f), p(15.2f, 19.8f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(8.8f, 19.8f), p(15.2f, 19.8f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.LEGS -> {
            drawLine(brush, p(7.5f, 4.5f), p(16.5f, 4.5f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(9.2f, 4.5f), p(8.2f, 12.5f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(8.2f, 12.5f), p(6.5f, 20f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(14.8f, 4.5f), p(15.8f, 12.5f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(15.8f, 12.5f), p(17.5f, 20f), stroke.width, StrokeCap.Round)
            drawCircle(Brush.linearGradient(listOf(cyan, violet)), 1.3f * u, p(8.2f, 12.5f))
            drawCircle(Brush.linearGradient(listOf(cyan, violet)), 1.3f * u, p(15.8f, 12.5f))
        }

        EmaaIconType.FREE_MOTION -> {
            drawRoundRect(brush, p(4f, 4f), Size(16f * u, 16f * u), CornerRadius(4f * u), style = stroke)
            val wave = Path().apply {
                moveTo(6.5f * u, 14.5f * u)
                cubicTo(9f * u, 8f * u, 14f * u, 16f * u, 17.5f * u, 9.5f * u)
            }
            drawPath(wave, Brush.linearGradient(listOf(cyan, violet)), style = stroke)
            drawCircle(solid, 1.3f * u, p(17.5f, 9.5f))
        }

        EmaaIconType.NEXT_VIDEO -> {
            drawLine(brush, p(12f, 18.5f), p(12f, 5.5f), stroke.width, StrokeCap.Round)
            val head = Path().apply {
                moveTo(7f * u, 10.5f * u)
                lineTo(12f * u, 5.5f * u)
                lineTo(17f * u, 10.5f * u)
            }
            drawPath(head, brush, style = stroke)
        }

        EmaaIconType.PREV_VIDEO -> {
            drawLine(brush, p(12f, 5.5f), p(12f, 18.5f), stroke.width, StrokeCap.Round)
            val head = Path().apply {
                moveTo(7f * u, 13.5f * u)
                lineTo(12f * u, 18.5f * u)
                lineTo(17f * u, 13.5f * u)
            }
            drawPath(head, brush, style = stroke)
        }

        EmaaIconType.VOLUME_UP -> {
            drawSpeakerBase(u, stroke, brush)
            drawArc(brush, -42f, 84f, false, p(13f, 8.2f), Size(5.2f * u, 7.6f * u), style = stroke)
            drawArc(brush, -46f, 92f, false, p(14.5f, 5.6f), Size(7f * u, 12.8f * u), style = stroke)
        }

        EmaaIconType.VOLUME_DOWN -> {
            drawSpeakerBase(u, stroke, brush)
            drawArc(brush, -42f, 84f, false, p(13f, 8.2f), Size(5.2f * u, 7.6f * u), style = stroke)
        }

        EmaaIconType.VOLUME_MUTE -> {
            drawSpeakerBase(u, stroke, brush)
            drawLine(brush, p(15.5f, 9.2f), p(20.5f, 14.8f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(20.5f, 9.2f), p(15.5f, 14.8f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.HEART_LIKE -> {
            val heart = Path().apply {
                moveTo(12f * u, 19.6f * u)
                cubicTo(5.2f * u, 14.8f * u, 3.6f * u, 10.4f * u, 5.2f * u, 7.2f * u)
                cubicTo(6.6f * u, 4.6f * u, 10.2f * u, 4.8f * u, 12f * u, 7.6f * u)
                cubicTo(13.8f * u, 4.8f * u, 17.4f * u, 4.6f * u, 18.8f * u, 7.2f * u)
                cubicTo(20.4f * u, 10.4f * u, 18.8f * u, 14.8f * u, 12f * u, 19.6f * u)
                close()
            }
            drawPath(heart, brush, style = stroke)
        }

        EmaaIconType.SCREENSHOT -> {
            // Corner viewfinder brackets + inner lens
            drawPath(Path().apply { moveTo(4f * u, 8.5f * u); lineTo(4f * u, 4.5f * u); lineTo(8.5f * u, 4.5f * u) }, brush, style = stroke)
            drawPath(Path().apply { moveTo(15.5f * u, 4.5f * u); lineTo(20f * u, 4.5f * u); lineTo(20f * u, 8.5f * u) }, brush, style = stroke)
            drawPath(Path().apply { moveTo(4f * u, 15.5f * u); lineTo(4f * u, 19.5f * u); lineTo(8.5f * u, 19.5f * u) }, brush, style = stroke)
            drawPath(Path().apply { moveTo(15.5f * u, 19.5f * u); lineTo(20f * u, 19.5f * u); lineTo(20f * u, 15.5f * u) }, brush, style = stroke)
            drawCircle(brush, 3.2f * u, p(12f, 12f), style = stroke)
        }

        EmaaIconType.MIC -> {
            drawRoundRect(brush, p(9f, 3.5f), Size(6f * u, 10f * u), CornerRadius(3f * u), style = stroke)
            drawArc(brush, 0f, 180f, false, p(6f, 8.5f), Size(12f * u, 8.8f * u), style = stroke)
            drawLine(brush, p(12f, 17.3f), p(12f, 20.8f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(8.8f, 20.8f), p(15.2f, 20.8f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.SEARCH -> {
            drawCircle(brush, 6.6f * u, p(10.8f, 10.8f), style = stroke)
            drawLine(brush, p(15.8f, 15.8f), p(20.2f, 20.2f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.CAMERA -> {
            val body = Path().apply {
                moveTo(3.5f * u, 8.5f * u)
                lineTo(7.4f * u, 8.5f * u)
                lineTo(9.2f * u, 5.5f * u)
                lineTo(14.8f * u, 5.5f * u)
                lineTo(16.6f * u, 8.5f * u)
                lineTo(20.5f * u, 8.5f * u)
                lineTo(20.5f * u, 18.8f * u)
                lineTo(3.5f * u, 18.8f * u)
                close()
            }
            drawPath(body, brush, style = stroke)
            drawCircle(brush, 3.2f * u, p(12f, 13.5f), style = stroke)
        }

        EmaaIconType.SETTINGS -> {
            drawCircle(brush, 3.2f * u, p(12f, 12f), style = stroke)
            drawCircle(brush, 7.6f * u, p(12f, 12f), style = stroke)
            for (angle in 0 until 360 step 45) {
                val rad = Math.toRadians(angle.toDouble())
                val x1 = 12f + 7.6f * kotlin.math.cos(rad).toFloat()
                val y1 = 12f + 7.6f * kotlin.math.sin(rad).toFloat()
                val x2 = 12f + 9.6f * kotlin.math.cos(rad).toFloat()
                val y2 = 12f + 9.6f * kotlin.math.sin(rad).toFloat()
                drawLine(brush, p(x1, y1), p(x2, y2), stroke.width, StrokeCap.Round)
            }
        }

        EmaaIconType.HOME -> {
            val house = Path().apply {
                moveTo(4f * u, 11.2f * u)
                lineTo(12f * u, 4.2f * u)
                lineTo(20f * u, 11.2f * u)
                lineTo(20f * u, 19.5f * u)
                lineTo(4f * u, 19.5f * u)
                close()
            }
            drawPath(house, brush, style = stroke)
            drawLine(brush, p(9.5f, 19.5f), p(9.5f, 14f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(14.5f, 19.5f), p(14.5f, 14f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.BACK -> {
            drawLine(brush, p(6f, 12f), p(18.5f, 12f), stroke.width, StrokeCap.Round)
            val head = Path().apply {
                moveTo(13.2f * u, 6.8f * u)
                lineTo(18.5f * u, 12f * u)
                lineTo(13.2f * u, 17.2f * u)
            }
            drawPath(head, brush, style = stroke)
        }

        EmaaIconType.OPEN_APP -> {
            drawRoundRect(brush, p(4.5f, 4.5f), Size(15f * u, 15f * u), CornerRadius(4.2f * u), style = stroke)
            drawLine(brush, p(10f, 14f), p(15.5f, 8.5f), stroke.width, StrokeCap.Round)
            drawPath(Path().apply { moveTo(11f * u, 8.5f * u); lineTo(15.5f * u, 8.5f * u); lineTo(15.5f * u, 13f * u) }, brush, style = stroke)
        }

        EmaaIconType.TAP_POINT -> {
            drawCircle(brush, 3f * u, p(12f, 12f), style = stroke)
            drawCircle(Brush.linearGradient(listOf(cyan, violet)), 7.2f * u, p(12f, 12f), style = stroke)
            drawCircle(solid, 1.1f * u, p(12f, 12f))
        }

        EmaaIconType.SWIPE_POINT -> {
            drawCircle(brush, 2.4f * u, p(6.5f, 17.5f), style = stroke)
            drawLine(brush, p(8.5f, 15.5f), p(17.5f, 6.5f), stroke.width, StrokeCap.Round)
            drawPath(Path().apply { moveTo(12.8f * u, 6.5f * u); lineTo(17.5f * u, 6.5f * u); lineTo(17.5f * u, 11.2f * u) }, brush, style = stroke)
        }

        EmaaIconType.LAB -> {
            val flask = Path().apply {
                moveTo(9.5f * u, 4f * u)
                lineTo(14.5f * u, 4f * u)
                moveTo(10f * u, 4f * u)
                lineTo(10f * u, 9.8f * u)
                lineTo(5.2f * u, 18.2f * u)
                cubicTo(4.6f * u, 19.2f * u, 5.4f * u, 20.4f * u, 6.6f * u, 20.4f * u)
                lineTo(17.4f * u, 20.4f * u)
                cubicTo(18.6f * u, 20.4f * u, 19.4f * u, 19.2f * u, 18.8f * u, 18.2f * u)
                lineTo(14f * u, 9.8f * u)
                lineTo(14f * u, 4f * u)
            }
            drawPath(flask, brush, style = stroke)
            drawLine(Brush.linearGradient(listOf(cyan, violet)), p(7.6f, 15.5f), p(16.4f, 15.5f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.MY_GESTURES -> {
            drawCircle(brush, 5.2f * u, p(10f, 10f), style = stroke)
            drawArc(brush, 15f, 150f, false, p(7.5f, 9.5f), Size(5f * u, 3.2f * u), style = stroke)
            drawLine(Brush.linearGradient(listOf(cyan, violet)), p(18f, 14f), p(18f, 20.5f), stroke.width, StrokeCap.Round)
            drawLine(Brush.linearGradient(listOf(cyan, violet)), p(14.8f, 17.2f), p(21.2f, 17.2f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.ACCESSIBILITY -> {
            drawCircle(brush, 2.3f * u, p(12f, 5.2f), style = stroke)
            drawLine(brush, p(5f, 10f), p(19f, 10f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(12f, 10f), p(12f, 14.8f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(12f, 14.8f), p(8.5f, 20.2f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(12f, 14.8f), p(15.5f, 20.2f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.APPS -> {
            drawRoundRect(brush, p(4.5f, 4.5f), Size(6f * u, 6f * u), CornerRadius(1.8f * u), style = stroke)
            drawRoundRect(brush, p(13.5f, 4.5f), Size(6f * u, 6f * u), CornerRadius(1.8f * u), style = stroke)
            drawRoundRect(brush, p(4.5f, 13.5f), Size(6f * u, 6f * u), CornerRadius(1.8f * u), style = stroke)
            drawRoundRect(brush, p(13.5f, 13.5f), Size(6f * u, 6f * u), CornerRadius(1.8f * u), style = stroke)
        }

        EmaaIconType.SUN_MOON -> {
            val moon = Path().apply {
                moveTo(15.5f * u, 4.5f * u)
                cubicTo(10f * u, 5.2f * u, 6.2f * u, 9.6f * u, 6.8f * u, 14.8f * u)
                cubicTo(7.4f * u, 19f * u, 11.4f * u, 21f * u, 15.8f * u, 19.6f * u)
                cubicTo(12.2f * u, 18.8f * u, 10.6f * u, 15.6f * u, 11.4f * u, 12f * u)
                cubicTo(12f * u, 9f * u, 13.8f * u, 6.4f * u, 15.5f * u, 4.5f * u)
                close()
            }
            drawPath(moon, brush, style = stroke)
        }

        EmaaIconType.VIBRATE -> {
            drawRoundRect(brush, p(8f, 4.5f), Size(8f * u, 15f * u), CornerRadius(2.2f * u), style = stroke)
            drawLine(brush, p(4.5f, 8.2f), p(4.5f, 15.8f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(19.5f, 8.2f), p(19.5f, 15.8f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.BELL -> {
            val bell = Path().apply {
                moveTo(6f * u, 16.5f * u)
                lineTo(18f * u, 16.5f * u)
                lineTo(17f * u, 14.5f * u)
                lineTo(17f * u, 10.5f * u)
                cubicTo(17f * u, 7.2f * u, 14.8f * u, 5f * u, 12f * u, 5f * u)
                cubicTo(9.2f * u, 5f * u, 7f * u, 7.2f * u, 7f * u, 10.5f * u)
                lineTo(7f * u, 14.5f * u)
                close()
            }
            drawPath(bell, brush, style = stroke)
            drawArc(brush, 0f, 180f, false, p(10f, 17.2f), Size(4f * u, 2.8f * u), style = stroke)
        }

        EmaaIconType.SLIDERS -> {
            drawLine(brush, p(4.5f, 7.5f), p(19.5f, 7.5f), stroke.width, StrokeCap.Round)
            drawCircle(solid, 2f * u, p(9.5f, 7.5f))
            drawLine(brush, p(4.5f, 16.5f), p(19.5f, 16.5f), stroke.width, StrokeCap.Round)
            drawCircle(solid, 2f * u, p(15f, 16.5f))
        }

        EmaaIconType.TIMER -> {
            drawCircle(brush, 7.5f * u, p(12f, 13f), style = stroke)
            drawLine(brush, p(9.5f, 3.5f), p(14.5f, 3.5f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(12f, 13f), p(15f, 10f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.REPLAY -> {
            drawArc(brush, -30f, 290f, false, p(5f, 5f), Size(14f * u, 14f * u), style = stroke)
            drawPath(Path().apply { moveTo(14.5f * u, 4f * u); lineTo(18.5f * u, 7f * u); lineTo(14.5f * u, 10f * u) }, brush, style = stroke)
        }

        EmaaIconType.EDIT -> {
            val pen = Path().apply {
                moveTo(5f * u, 19f * u)
                lineTo(6.6f * u, 14.2f * u)
                lineTo(15.8f * u, 5f * u)
                lineTo(19f * u, 8.2f * u)
                lineTo(9.8f * u, 17.4f * u)
                close()
            }
            drawPath(pen, brush, style = stroke)
        }

        EmaaIconType.TRASH -> {
            drawLine(brush, p(4.5f, 7f), p(19.5f, 7f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(9.5f, 4.5f), p(14.5f, 4.5f), stroke.width, StrokeCap.Round)
            drawRoundRect(brush, p(6.5f, 7f), Size(11f * u, 12.8f * u), CornerRadius(2f * u), style = stroke)
            drawLine(brush, p(10f, 10.5f), p(10f, 16.5f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(14f, 10.5f), p(14f, 16.5f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.CLOCK -> {
            drawCircle(brush, 8.2f * u, p(12f, 12f), style = stroke)
            drawLine(brush, p(12f, 7.5f), p(12f, 12f), stroke.width, StrokeCap.Round)
            drawLine(brush, p(12f, 12f), p(15.5f, 14f), stroke.width, StrokeCap.Round)
        }

        EmaaIconType.BATTERY -> {
            drawRoundRect(brush, p(3.5f, 7.5f), Size(15.5f * u, 9f * u), CornerRadius(2.4f * u), style = stroke)
            drawLine(brush, p(20.6f, 10.2f), p(20.6f, 13.8f), stroke.width, StrokeCap.Round)
            drawRoundRect(Brush.linearGradient(listOf(cyan, violet)), p(6f, 10f), Size(8.5f * u, 4f * u), CornerRadius(1f * u))
        }
    }
}

private fun DrawScope.drawHandPalmPath(u: Float, stroke: Stroke, brush: Brush, offsetY: Float) {
    val dy = offsetY * u
    drawLine(brush, Offset(9f * u, 12f * u + dy), Offset(9f * u, 6.2f * u + dy), stroke.width, StrokeCap.Round)
    drawLine(brush, Offset(12f * u, 11.5f * u + dy), Offset(12f * u, 5f * u + dy), stroke.width, StrokeCap.Round)
    drawLine(brush, Offset(15f * u, 12f * u + dy), Offset(15f * u, 6.4f * u + dy), stroke.width, StrokeCap.Round)
    drawLine(brush, Offset(17.5f * u, 13.5f * u + dy), Offset(17.5f * u, 9f * u + dy), stroke.width, StrokeCap.Round)
    drawLine(brush, Offset(6.6f * u, 14.5f * u + dy), Offset(4.8f * u, 11.4f * u + dy), stroke.width, StrokeCap.Round)
    drawArc(
        brush = brush,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(6.5f * u, 10.5f * u + dy),
        size = Size(11f * u, 8.2f * u),
        style = stroke
    )
}

private fun DrawScope.drawSpeakerBase(u: Float, stroke: Stroke, brush: Brush) {
    val spk = Path().apply {
        moveTo(4f * u, 9.6f * u)
        lineTo(7.8f * u, 9.6f * u)
        lineTo(12.2f * u, 5.8f * u)
        lineTo(12.2f * u, 18.2f * u)
        lineTo(7.8f * u, 14.4f * u)
        lineTo(4f * u, 14.4f * u)
        close()
    }
    drawPath(spk, brush, style = stroke)
}
