package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalTutorPalette
import kotlin.math.ceil

/**
 * Lightweight geometric Stamp & Mandana-inspired decorative border strip.
 * Uses pure Compose Canvas with static geometry (zero animation/battery overhead).
 */
@Composable
fun MandanaStampStrip(
    modifier: Modifier = Modifier,
    height: Dp = 14.dp,
    patternColor: Color = LocalTutorPalette.current.mandanaPattern,
    dotColor: Color = LocalTutorPalette.current.mandanaGold.copy(alpha = 0.55f)
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val step = h * 1.45f
        val count = ceil(w / step).toInt() + 1

        // Subtle baseline hairline
        drawLine(
            color = patternColor,
            start = Offset(0f, midY),
            end = Offset(w, midY),
            strokeWidth = 1.dp.toPx()
        )

        val strokePx = 1.15.dp.toPx()
        val diamondR = h * 0.34f
        val dotR = h * 0.11f
        val diamondStroke = Stroke(width = strokePx)
        val diamondColor = patternColor.copy(alpha = (patternColor.alpha * 1.7f).coerceAtMost(0.65f))
        val sideDotColor = patternColor.copy(alpha = (patternColor.alpha * 1.5f).coerceAtMost(0.55f))
        val diamond = Path()

        for (i in 0..count) {
            val cx = i * step + step * 0.5f
            if (cx - diamondR > w) break

            // Mandana diamond motif (reuse single Path to avoid GC churn)
            diamond.reset()
            diamond.moveTo(cx, midY - diamondR)
            diamond.lineTo(cx + diamondR, midY)
            diamond.lineTo(cx, midY + diamondR)
            diamond.lineTo(cx - diamondR, midY)
            diamond.close()
            drawPath(path = diamond, color = diamondColor, style = diamondStroke)
            // Center bindi dot
            drawCircle(
                color = dotColor,
                radius = dotR,
                center = Offset(cx, midY)
            )
            // Stamp-perforation side dots between diamonds
            val midBetween = cx + step * 0.5f
            if (midBetween < w) {
                drawCircle(
                    color = sideDotColor,
                    radius = dotR * 0.8f,
                    center = Offset(midBetween, midY)
                )
            }
        }
    }
}

/**
 * Subtle stamp-perforated corner & Mandana lotus-star backdrop for hero headers and footer cards.
 */
@Composable
fun MandanaCornerBackdrop(
    modifier: Modifier = Modifier,
    accentColor: Color = LocalTutorPalette.current.mandanaPattern,
    goldColor: Color = LocalTutorPalette.current.mandanaGold.copy(alpha = 0.32f)
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.2.dp.toPx()

        // Vintage stamp scalloped dots along top and bottom inner margin
        val margin = 5.dp.toPx()
        val scallopSpacing = 12.dp.toPx()
        val dotRadius = 1.8.dp.toPx()
        var x = scallopSpacing * 0.5f
        while (x < w - margin) {
            drawCircle(color = accentColor, radius = dotRadius, center = Offset(x, margin))
            drawCircle(color = accentColor, radius = dotRadius, center = Offset(x, h - margin))
            x += scallopSpacing
        }

        // Right-side concentric Mandana 8-point geometric star (simple, serene, crisp)
        val cx = w - h * 0.45f
        val cy = h * 0.52f
        val rOuter = minOf(h * 0.42f, 44.dp.toPx())
        val rInner = rOuter * 0.58f

        drawCircle(
            color = accentColor,
            radius = rOuter,
            center = Offset(cx, cy),
            style = Stroke(width = stroke)
        )
        drawCircle(
            color = goldColor,
            radius = rInner,
            center = Offset(cx, cy),
            style = Stroke(width = stroke)
        )

        // Rotated square + diamond (Mandana sacred geometry)
        val diamond = Path().apply {
            moveTo(cx, cy - rOuter)
            lineTo(cx + rOuter, cy)
            lineTo(cx, cy + rOuter)
            lineTo(cx - rOuter, cy)
            close()
        }
        drawPath(path = diamond, color = accentColor, style = Stroke(width = stroke))

        val sq = rOuter * 0.707f
        val square = Path().apply {
            moveTo(cx - sq, cy - sq)
            lineTo(cx + sq, cy - sq)
            lineTo(cx + sq, cy + sq)
            lineTo(cx - sq, cy + sq)
            close()
        }
        drawPath(path = square, color = goldColor, style = Stroke(width = stroke))
        drawCircle(color = goldColor, radius = 3.dp.toPx(), center = Offset(cx, cy))
    }
}

/**
 * Full-screen ultra-subtle Mandana & vintage stamp lattice background.
 * Keeps card typography crisp while adding refined Rajasthani geometric artistry
 * with zero animations and negligible GPU/battery impact.
 */
@Composable
fun MandanaPageBackground(
    modifier: Modifier = Modifier
) {
    val palette = LocalTutorPalette.current
    val baseLineColor = palette.mandanaPattern.copy(alpha = if (palette.isDark) 0.08f else 0.055f)
    val dotColor = palette.mandanaGold.copy(alpha = if (palette.isDark) 0.11f else 0.085f)
    val medallionColor = palette.mandanaPattern.copy(alpha = if (palette.isDark) 0.13f else 0.09f)
    val medallionGold = palette.mandanaGold.copy(alpha = if (palette.isDark) 0.14f else 0.10f)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeThin = 0.85.dp.toPx()
        val tile = 54.dp.toPx()

        // 1. Whisper-light Mandana diamond-and-bindi lattice across the canvas
        val cols = ceil(w / tile).toInt() + 1
        val rows = ceil(h / tile).toInt() + 1
        val half = tile * 0.5f
        val diamondR = tile * 0.24f
        val dotR = 1.35.dp.toPx()
        val latticeStroke = Stroke(width = strokeThin)
        val latticePath = Path()

        for (r in 0..rows) {
            val cy = r * tile
            for (c in 0..cols) {
                val cx = c * tile + if (r % 2 == 1) half else 0f
                if (cx - diamondR > w || cy - diamondR > h) continue

                latticePath.moveTo(cx, cy - diamondR)
                latticePath.lineTo(cx + diamondR, cy)
                latticePath.lineTo(cx, cy + diamondR)
                latticePath.lineTo(cx - diamondR, cy)
                latticePath.close()
                drawCircle(color = dotColor, radius = dotR, center = Offset(cx, cy))
            }
        }
        drawPath(path = latticePath, color = baseLineColor, style = latticeStroke)

        // 2. Top-right serene Mandana 8-point lotus medallion watermark
        drawMandanaMedallion(
            cx = w - 24.dp.toPx(),
            cy = 48.dp.toPx(),
            radius = 84.dp.toPx(),
            strokeWidth = 1.1.dp.toPx(),
            primary = medallionColor,
            gold = medallionGold
        )

        // 3. Bottom-left complementary Mandana corner medallion
        drawMandanaMedallion(
            cx = 22.dp.toPx(),
            cy = h - 64.dp.toPx(),
            radius = 74.dp.toPx(),
            strokeWidth = 1.05.dp.toPx(),
            primary = medallionColor,
            gold = medallionGold
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMandanaMedallion(
    cx: Float,
    cy: Float,
    radius: Float,
    strokeWidth: Float,
    primary: Color,
    gold: Color
) {
    // Outer scalloped stamp ring (16 subtle beads)
    val beadRingR = radius * 1.08f
    val beadR = 2.dp.toPx()
    val steps = 16
    for (i in 0 until steps) {
        val angle = (i.toDouble() / steps) * Math.PI * 2.0
        val bx = cx + (beadRingR * kotlin.math.cos(angle)).toFloat()
        val by = cy + (beadRingR * kotlin.math.sin(angle)).toFloat()
        drawCircle(color = gold, radius = beadR, center = Offset(bx, by))
    }

    // Concentric sacred circles
    drawCircle(color = primary, radius = radius, center = Offset(cx, cy), style = Stroke(width = strokeWidth))
    drawCircle(color = gold, radius = radius * 0.68f, center = Offset(cx, cy), style = Stroke(width = strokeWidth))
    drawCircle(color = primary, radius = radius * 0.34f, center = Offset(cx, cy), style = Stroke(width = strokeWidth))

    // 8-point Mandana interlocking squares (diamond + upright square)
    val diamond = Path().apply {
        moveTo(cx, cy - radius)
        lineTo(cx + radius, cy)
        lineTo(cx, cy + radius)
        lineTo(cx - radius, cy)
        close()
    }
    drawPath(path = diamond, color = primary, style = Stroke(width = strokeWidth))

    val sq = radius * 0.7071f
    val square = Path().apply {
        moveTo(cx - sq, cy - sq)
        lineTo(cx + sq, cy - sq)
        lineTo(cx + sq, cy + sq)
        lineTo(cx - sq, cy + sq)
        close()
    }
    drawPath(path = square, color = gold, style = Stroke(width = strokeWidth))

    // Inner lotus diamond
    val innerR = radius * 0.48f
    val innerDiamond = Path().apply {
        moveTo(cx, cy - innerR)
        lineTo(cx + innerR, cy)
        lineTo(cx, cy + innerR)
        lineTo(cx - innerR, cy)
        close()
    }
    drawPath(path = innerDiamond, color = primary, style = Stroke(width = strokeWidth))
    drawCircle(color = gold, radius = 3.2.dp.toPx(), center = Offset(cx, cy))
}
