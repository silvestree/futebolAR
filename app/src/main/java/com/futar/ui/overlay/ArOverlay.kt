package com.futar.ui.overlay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.futar.processing.NativeProcessor
import com.futar.ui.ShotMarker
import com.futar.ui.ShotType

private val COLOR_GOL   = Color(0xFF4CAF50)   // verde
private val COLOR_TRAVE = Color(0xFFFFEB3B)   // amarelo
private val COLOR_FORA  = Color(0xFFF44336)   // vermelho

/**
 * @param frameScale  max(vW/fW, vH/fH) — escala FILL_CENTER
 * @param frameOffX   deslocamento X da imagem no preview
 * @param frameOffY   deslocamento Y da imagem no preview
 */
@Composable
fun ArOverlay(
    result:      NativeProcessor.FrameResult?,
    goalCorners: List<Offset>?,
    shotMarkers: List<ShotMarker> = emptyList(),
    frameScale:  Float = 1f,
    frameOffX:   Float = 0f,
    frameOffY:   Float = 0f,
    modifier:    Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {

        fun f2s(x: Float, y: Float) = Offset(x * frameScale + frameOffX, y * frameScale + frameOffY)

        // ── Frame do gol (coordenadas de tela, vindas do CameraScreen) ────────
        goalCorners?.takeIf { it.size == 4 }?.let { c ->
            val path = Path().apply {
                moveTo(c[0].x, c[0].y); lineTo(c[1].x, c[1].y)
                lineTo(c[2].x, c[2].y); lineTo(c[3].x, c[3].y); close()
            }
            drawPath(path, Color.White.copy(alpha = 0.10f), style = Fill)
            drawPath(path, Color(0xFF00FF88), style = Stroke(width = 2.dp.toPx()))
        }

        // ── Marcadores de chutes acumulados ───────────────────────────────────
        if (goalCorners?.size == 4) {
            shotMarkers.forEach { marker ->
                drawShotMarker(marker, goalCorners)
            }
        }

        result ?: return@Canvas

        // ── Bola detectada (frame → tela) ─────────────────────────────────────
        if (result.ballDetected) {
            val pos          = f2s(result.ballX, result.ballY)
            val screenRadius = if (result.ballRadius > 1f) result.ballRadius * frameScale
                               else 16.dp.toPx()
            val conf         = result.ballConfidence.coerceIn(0f, 1f)
            val ballColor    = if (conf >= 0.55f) Color.Yellow else Color(0xFFFF9800)

            drawCircle(ballColor.copy(alpha = 0.20f + conf * 0.20f), screenRadius, pos)
            drawCircle(ballColor.copy(alpha = 0.60f + conf * 0.40f), screenRadius, pos,
                       style = Stroke(2.5f.dp.toPx()))
            drawCrosshair(pos, ballColor.copy(alpha = 0.75f + conf * 0.25f))
        }

        // ── Flash de gol (marcador de entrada piscante, estado atual) ─────────
        if (result.shotState == 3 && result.entryX >= 0f && goalCorners?.size == 4) {
            goalEntryPoint(result.entryX, result.entryY, goalCorners!!)?.let { entry ->
                drawCircle(Color.White, 8.dp.toPx(), entry)
                drawCircle(COLOR_GOL.copy(alpha = 0.5f), 28.dp.toPx(), entry)
            }
        }
    }
}

// ─── Helpers ─────────────────────────────────────────────────────────────────

/** Converte entryX/Y (percentuais, podem estar fora de 0-100) para coordenadas de tela. */
private fun goalEntryPoint(entryX: Float, entryY: Float, corners: List<Offset>): Offset? {
    val nx = entryX / 100f
    val ny = entryY / 100f
    val top    = lerp(corners[0], corners[1], nx)
    val bottom = lerp(corners[3], corners[2], nx)
    return lerp(top, bottom, 1f - ny)
}

private fun lerp(a: Offset, b: Offset, t: Float) =
    Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

private fun DrawScope.drawShotMarker(marker: ShotMarker, corners: List<Offset>) {
    val pos   = goalEntryPoint(marker.entryX, marker.entryY, corners) ?: return
    val color = when (marker.type) {
        ShotType.GOL   -> COLOR_GOL
        ShotType.TRAVE -> COLOR_TRAVE
        ShotType.FORA  -> COLOR_FORA
    }
    // Halo externo semi-transparente
    drawCircle(color.copy(alpha = 0.30f), 20.dp.toPx(), pos)
    // Ponto central sólido
    drawCircle(color, 9.dp.toPx(), pos)
    // Borda branca para contraste sobre a imagem
    drawCircle(Color.White.copy(alpha = 0.60f), 9.dp.toPx(), pos,
               style = Stroke(1.5f.dp.toPx()))
}

private fun DrawScope.drawCrosshair(center: Offset, color: Color) {
    val arm = 9.dp.toPx()
    val w   = 1.5f.dp.toPx()
    drawLine(color, Offset(center.x - arm, center.y), Offset(center.x + arm, center.y), w)
    drawLine(color, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm), w)
}
