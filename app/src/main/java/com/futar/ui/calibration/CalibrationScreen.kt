package com.futar.ui.calibration

import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.futar.processing.NativeProcessor
import com.futar.ui.camera.CameraViewModel
import java.util.concurrent.Executors
import kotlin.math.sqrt

private enum class CalibMode { GOAL, BALL }
private enum class BallStepState { DONE, ACTIVE, PENDING }

private val CORNER_COLORS = listOf(
    Color(0xFF4CAF50), Color(0xFF2196F3), Color(0xFFFF9800), Color(0xFFF44336)
)
private val CORNER_LABELS_SHORT = listOf("↖ Sup. Esq.", "↗ Sup. Dir.", "↘ Inf. Dir.", "↙ Inf. Esq.")
private val CORNER_LABELS_LONG  = listOf("Superior Esq.", "Superior Dir.", "Inferior Dir.", "Inferior Esq.")
private val CORNER_ICONS        = listOf("↖", "↗", "↘", "↙")

// Paleta da sidebar (escura independente do tema)
private val SBG   = Color(0xFF0E1117)   // fundo principal
private val SHdr  = Color(0xFF161B27)   // cabeçalho
private val SDiv  = Color(0xFF252B3B)   // divisores

@Composable
fun CalibrationScreen(
    navController: NavController,
    viewModel: CameraViewModel
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    var mode         by remember { mutableStateOf(CalibMode.GOAL) }
    val goalCorners   = remember { mutableStateListOf<Offset>() }
    var ballCenter   by remember { mutableStateOf<Offset?>(null) }
    var ballRadiusPx by remember { mutableFloatStateOf(50f) }
    var sampledColor by remember { mutableStateOf<Color?>(null) }

    var previewSize by remember { mutableStateOf(IntSize(1, 1)) }
    val lastYPlane  = remember { mutableStateOf<ByteArray?>(null) }
    val lastUVPlane = remember { mutableStateOf<ByteArray?>(null) }
    var lastFrameW  by remember { mutableIntStateOf(1280) }
    var lastFrameH  by remember { mutableIntStateOf(720) }

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { analyzerExecutor.shutdown() } }

    val scale by remember(previewSize) {
        derivedStateOf { maxOf(previewSize.width.toFloat() / lastFrameW, previewSize.height.toFloat() / lastFrameH) }
    }
    val viewOffX by remember(previewSize, scale) {
        derivedStateOf { (previewSize.width  - lastFrameW * scale) / 2f }
    }
    val viewOffY by remember(previewSize, scale) {
        derivedStateOf { (previewSize.height - lastFrameH * scale) / 2f }
    }

    fun screenToFrame(pt: Offset) = Offset(
        ((pt.x - viewOffX) / scale).coerceIn(0f, lastFrameW.toFloat()),
        ((pt.y - viewOffY) / scale).coerceIn(0f, lastFrameH.toFloat())
    )

    fun onTap(tapScreen: Offset) {
        when (mode) {
            CalibMode.GOAL -> { if (goalCorners.size < 4) goalCorners.add(tapScreen) }
            CalibMode.BALL -> {
                val c = ballCenter
                if (c != null) {
                    val h = Offset(c.x + ballRadiusPx, c.y)
                    val d = (tapScreen - h).run { sqrt(x * x + y * y) }
                    if (d < 30f) return
                }
                ballCenter   = tapScreen
                sampledColor = null
            }
        }
    }

    fun sampleBallColor() {
        val c   = ballCenter ?: return
        val y   = lastYPlane.value  ?: return
        val uv  = lastUVPlane.value ?: return
        val fp  = screenToFrame(c)
        val fr  = ballRadiusPx / scale
        val hsv = NativeProcessor.nativeSampleBallAtPoint(y, uv, lastFrameW, lastFrameH, fp.x, fp.y, fr)
        if (hsv.size >= 6) {
            NativeProcessor.nativeSetBallHsvRange(hsv)
            sampledColor = Color.hsv(
                hue        = (hsv[0] + hsv[3]) / 2f / 179f * 360f,
                saturation = (hsv[1] + hsv[4]) / 2f / 255f,
                value      = (hsv[2] + hsv[5]) / 2f / 255f
            )
            viewModel.onBallCalibrated()
        }
    }

    // ── Layout raiz: sidebar esquerda + área da câmera ────────────────────────
    Row(modifier = Modifier.fillMaxSize().background(Color.Black)) {

        // ══════════════════════════════════════════════════════════════════════
        // SIDEBAR ESQUERDA
        // ══════════════════════════════════════════════════════════════════════
        Column(
            modifier = Modifier
                .width(184.dp)
                .fillMaxHeight()
                .background(SBG)
        ) {

            // ── Cabeçalho ────────────────────────────────────────────────────
            Row(
                modifier          = Modifier.fillMaxWidth().background(SHdr).padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { navController.popBackStack() }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White)
                }
                Text("Calibrar", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
            }

            HorizontalDivider(color = SDiv)

            // ── Seletor de modo ──────────────────────────────────────────────
            Row(
                modifier              = Modifier.fillMaxWidth().padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ModeButton(
                    label    = "⚽  Gol",
                    selected = mode == CalibMode.GOAL,
                    onClick  = { mode = CalibMode.GOAL; goalCorners.clear() },
                    modifier = Modifier.weight(1f)
                )
                ModeButton(
                    label    = "●  Bola",
                    selected = mode == CalibMode.BALL,
                    onClick  = { mode = CalibMode.BALL; ballCenter = null; sampledColor = null },
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = SDiv)

            // ── Passos guiados (rolável) ─────────────────────────────────────
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                when (mode) {
                    CalibMode.GOAL -> GoalStepList(cornersPlaced = goalCorners.size)
                    CalibMode.BALL -> BallStepList(ballCenter = ballCenter, sampledColor = sampledColor)
                }

                // Diagrama miniatura do gol (dentro da área rolável)
                if (mode == CalibMode.GOAL) {
                    HorizontalDivider(color = SDiv)
                    GoalDiagram(
                        currentCorner = goalCorners.size.coerceAtMost(3),
                        cornersPlaced = goalCorners.size,
                        modifier      = Modifier.fillMaxWidth().height(68.dp).padding(horizontal = 20.dp, vertical = 6.dp)
                    )
                }
            }

            // ── Botões de ação — sempre visíveis na base ─────────────────────
            HorizontalDivider(color = SDiv)

            when (mode) {
                CalibMode.GOAL -> GoalActions(
                    corners   = goalCorners,
                    onReset   = { goalCorners.clear() },
                    onConfirm = {
                        viewModel.onGoalCalibratedWithFrameCorners(goalCorners.map { screenToFrame(it) })
                        navController.popBackStack()
                    }
                )
                CalibMode.BALL -> BallActions(
                    ballCenter   = ballCenter,
                    sampledColor = sampledColor,
                    onReset      = { ballCenter = null; sampledColor = null },
                    onSample     = ::sampleBallColor,
                    onConfirm    = { navController.popBackStack() }
                )
            }
        }

        // ══════════════════════════════════════════════════════════════════════
        // ÁREA DA CÂMERA
        // ══════════════════════════════════════════════════════════════════════
        Box(
            modifier = Modifier.fillMaxSize().onGloballyPositioned { coords ->
                previewSize = IntSize(coords.size.width, coords.size.height)
            }
        ) {
            AndroidView(
                factory = { ctx ->
                    val pv = PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
                    ProcessCameraProvider.getInstance(ctx).addListener({
                        val provider = ProcessCameraProvider.getInstance(ctx).get()
                        val preview  = Preview.Builder().build().also { it.setSurfaceProvider(pv.surfaceProvider) }
                        val analysis = ImageAnalysis.Builder()
                            .setTargetResolution(Size(1280, 720))
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                            .build()
                            .also { ia ->
                                ia.setAnalyzer(analyzerExecutor) { image ->
                                    val yBuf  = image.planes[0].buffer
                                    val uvBuf = image.planes[1].buffer
                                    yBuf.rewind(); uvBuf.rewind()
                                    lastYPlane.value  = ByteArray(yBuf.remaining()).also  { yBuf.get(it)  }
                                    lastUVPlane.value = ByteArray(uvBuf.remaining()).also { uvBuf.get(it) }
                                    lastFrameW = image.width
                                    lastFrameH = image.height
                                    image.close()
                                }
                            }
                        try {
                            provider.unbindAll()
                            provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                        } catch (e: Exception) {
                            android.util.Log.e("CalibScreen", "Camera bind failed", e)
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    pv
                },
                modifier = Modifier.fillMaxSize()
            )

            when (mode) {
                CalibMode.GOAL -> GoalOverlay(corners = goalCorners, onTap = ::onTap, modifier = Modifier.fillMaxSize())
                CalibMode.BALL -> BallOverlay(
                    center         = ballCenter,
                    radius         = ballRadiusPx,
                    sampledColor   = sampledColor,
                    onTap          = ::onTap,
                    onRadiusChange = { ballRadiusPx = it.coerceAtLeast(15f) },
                    modifier       = Modifier.fillMaxSize()
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Sidebar — componentes comuns
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun ModeButton(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Button(
        onClick        = onClick,
        modifier       = modifier.height(34.dp),
        colors         = ButtonDefaults.buttonColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(0.08f),
            contentColor   = if (selected) Color.White else Color.White.copy(0.5f)
        ),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
        shape          = RoundedCornerShape(6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Sidebar — Lista de passos do Gol
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun GoalStepList(cornersPlaced: Int) {
    Column(modifier = Modifier.fillMaxWidth()) {
        repeat(4) { idx ->
            GoalStepItem(index = idx, cornersPlaced = cornersPlaced)
            if (idx < 3) HorizontalDivider(color = SDiv.copy(0.5f), thickness = 0.5.dp)
        }
    }
}

@Composable
private fun GoalStepItem(index: Int, cornersPlaced: Int) {
    val placed  = index < cornersPlaced
    val active  = index == cornersPlaced
    val color   = CORNER_COLORS[index]
    val textCol = when { placed -> Color(0xFF81C784); active -> Color.White; else -> Color.White.copy(0.3f) }
    val badgeBg = when { placed -> Color(0xFF2E7D32); active -> color; else -> Color.White.copy(0.08f) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (active) color.copy(0.13f) else Color.Transparent)
            .then(if (active) Modifier.border(width = 1.dp, color = color.copy(0.35f), shape = RectangleShape) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Círculo numerado
        Box(
            modifier         = Modifier.size(26.dp).background(badgeBg, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text       = if (placed) "✓" else "${index + 1}",
                style      = MaterialTheme.typography.labelSmall,
                color      = Color.White,
                fontWeight = FontWeight.Bold
            )
        }

        // Rótulo do canto
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text       = "${CORNER_ICONS[index]}  ${CORNER_LABELS_LONG[index]}",
                style      = MaterialTheme.typography.labelMedium,
                color      = textCol,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
            )
            if (active) {
                Text("Toque na câmera →", style = MaterialTheme.typography.labelSmall, color = color.copy(0.85f))
            }
        }

        // Seta indicadora no passo ativo
        if (active) {
            Text("›", style = MaterialTheme.typography.titleMedium, color = color)
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Sidebar — Lista de passos da Bola
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun BallStepList(ballCenter: Offset?, sampledColor: Color?) {
    val step = when { ballCenter == null -> 1; sampledColor == null -> 2; else -> 3 }

    val steps = listOf(
        "Toque no centro\nda bola na câmera",
        "Ajuste o círculo\ne amostre a cor",
        "Confirme e\nfinalize"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        steps.forEachIndexed { idx, label ->
            BallStepItem(
                stepNum      = idx + 1,
                label        = label,
                state        = when {
                    idx + 1 < step  -> BallStepState.DONE
                    idx + 1 == step -> BallStepState.ACTIVE
                    else            -> BallStepState.PENDING
                },
                sampledColor = if (idx == 1) sampledColor else null
            )
            if (idx < steps.lastIndex) HorizontalDivider(color = SDiv.copy(0.5f), thickness = 0.5.dp)
        }
    }
}

@Composable
private fun BallStepItem(stepNum: Int, label: String, state: BallStepState, sampledColor: Color?) {
    val accent  = MaterialTheme.colorScheme.primary
    val badgeBg = when (state) {
        BallStepState.DONE    -> Color(0xFF2E7D32)
        BallStepState.ACTIVE  -> accent
        BallStepState.PENDING -> Color.White.copy(0.08f)
    }
    val textCol = when (state) {
        BallStepState.DONE    -> Color(0xFF81C784)
        BallStepState.ACTIVE  -> Color.White
        BallStepState.PENDING -> Color.White.copy(0.3f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (state == BallStepState.ACTIVE) accent.copy(0.10f) else Color.Transparent)
            .then(if (state == BallStepState.ACTIVE) Modifier.border(1.dp, accent.copy(0.3f), RectangleShape) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment     = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier         = Modifier.size(26.dp).background(badgeBg, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text       = if (state == BallStepState.DONE) "✓" else "$stepNum",
                style      = MaterialTheme.typography.labelSmall,
                color      = Color.White,
                fontWeight = FontWeight.Bold
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text       = label,
                style      = MaterialTheme.typography.labelMedium,
                color      = textCol,
                fontWeight = if (state == BallStepState.ACTIVE) FontWeight.SemiBold else FontWeight.Normal
            )
            // Amostra de cor detectada (aparece no passo 2 após amostrar)
            if (sampledColor != null) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(modifier = Modifier.size(14.dp).background(sampledColor, CircleShape))
                    Text("cor detectada ✓", style = MaterialTheme.typography.labelSmall, color = Color(0xFF81C784))
                }
            }
        }

        if (state == BallStepState.ACTIVE) {
            Text("›", style = MaterialTheme.typography.titleMedium, color = accent)
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Diagrama miniatura do gol com pulsação no canto ativo
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun GoalDiagram(currentCorner: Int, cornersPlaced: Int, modifier: Modifier) {
    val pulse by rememberInfiniteTransition(label = "p").animateFloat(
        initialValue  = 0.25f,
        targetValue   = 1f,
        animationSpec = infiniteRepeatable(tween(680, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label         = "a"
    )

    Canvas(modifier = modifier) {
        val m = 6.dp.toPx()
        val w = size.width
        val h = size.height
        val lc = Color.White.copy(0.45f)

        // Estrutura do gol
        drawLine(lc, Offset(m, h - m), Offset(w - m, h - m), 1.8f)   // chão
        drawLine(lc, Offset(m, m),     Offset(m, h - m),     1.8f)    // poste esq.
        drawLine(lc, Offset(w - m, m), Offset(w - m, h - m), 1.8f)   // poste dir.
        drawLine(lc, Offset(m, m),     Offset(w - m, m),     1.8f)    // travessa

        // 4 cantos: TL, TR, BR, BL
        val pts = listOf(Offset(m, m), Offset(w - m, m), Offset(w - m, h - m), Offset(m, h - m))
        pts.forEachIndexed { i, pt ->
            val placed = i < cornersPlaced
            val active = i == currentCorner && cornersPlaced < 4
            val c      = CORNER_COLORS[i]
            when {
                active -> {
                    drawCircle(c.copy(alpha = pulse * 0.38f), radius = 12.dp.toPx(), center = pt)
                    drawCircle(c, radius = 5.dp.toPx(), center = pt)
                }
                placed -> drawCircle(c, radius = 4.5f.dp.toPx(), center = pt)
                else   -> drawCircle(Color.White.copy(0.18f), radius = 3.5f.dp.toPx(), center = pt,
                                     style = Stroke(1f))
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Botões de ação (dentro da sidebar, layout vertical)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun GoalActions(corners: List<Offset>, onReset: () -> Unit, onConfirm: () -> Unit) {
    Column(
        modifier              = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement   = Arrangement.spacedBy(6.dp)
    ) {
        OutlinedButton(
            onClick  = onReset,
            modifier = Modifier.fillMaxWidth(),
            enabled  = corners.isNotEmpty()
        ) { Text("Resetar") }

        Button(
            onClick  = onConfirm,
            modifier = Modifier.fillMaxWidth(),
            enabled  = corners.size == 4
        ) { Text("Confirmar Gol") }
    }
}

@Composable
private fun BallActions(
    ballCenter: Offset?, sampledColor: Color?,
    onReset: () -> Unit, onSample: () -> Unit, onConfirm: () -> Unit
) {
    Column(
        modifier            = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        sampledColor?.let { color ->
            Row(
                modifier              = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.size(16.dp).background(color, CircleShape))
                Text("Cor amostrada", style = MaterialTheme.typography.labelSmall, color = Color(0xFF81C784))
            }
        }

        OutlinedButton(onClick = onReset, modifier = Modifier.fillMaxWidth(), enabled = ballCenter != null) {
            Text("Resetar")
        }
        Button(onClick = onSample, modifier = Modifier.fillMaxWidth(), enabled = ballCenter != null) {
            Text("Amostrar Cor")
        }
        Button(onClick = onConfirm, modifier = Modifier.fillMaxWidth(), enabled = sampledColor != null) {
            Text("Concluir ✓")
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Overlay do gol sobre a câmera
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun GoalOverlay(corners: List<Offset>, onTap: (Offset) -> Unit, modifier: Modifier) {
    Canvas(modifier = modifier.pointerInput(corners.size) { detectTapGestures { onTap(it) } }) {
        if (corners.size == 4) {
            val path = Path().apply {
                moveTo(corners[0].x, corners[0].y); lineTo(corners[1].x, corners[1].y)
                lineTo(corners[2].x, corners[2].y); lineTo(corners[3].x, corners[3].y); close()
            }
            drawPath(path, Color(0xFF00FF88).copy(0.18f), style = Fill)
            drawPath(path, Color(0xFF00FF88), style = Stroke(width = 2.5f.dp.toPx(), cap = StrokeCap.Round))
        } else if (corners.size >= 2) {
            val path = Path().apply {
                moveTo(corners[0].x, corners[0].y)
                corners.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(path, Color.White.copy(0.45f), style = Stroke(1.5f.dp.toPx(), cap = StrokeCap.Round))
        }
        corners.forEachIndexed { idx, pt ->
            drawCircle(CORNER_COLORS[idx], 14.dp.toPx(), pt)
            drawCircle(Color.White, 5.dp.toPx(), pt)
        }
    }

    // Rótulos flutuantes sobre os pontos marcados
    corners.forEachIndexed { idx, pt ->
        val density = LocalContext.current.resources.displayMetrics.density
        Box(modifier = Modifier.offset(x = (pt.x / density + 18).dp, y = (pt.y / density - 12).dp)) {
            Surface(color = CORNER_COLORS[idx].copy(0.88f), shape = RoundedCornerShape(4.dp)) {
                Text(
                    text     = CORNER_LABELS_SHORT[idx],
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    color    = Color.White,
                    style    = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Overlay da bola sobre a câmera
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun BallOverlay(
    center: Offset?, radius: Float, sampledColor: Color?,
    onTap: (Offset) -> Unit, onRadiusChange: (Float) -> Unit, modifier: Modifier
) {
    Canvas(
        modifier = modifier
            .pointerInput(center) {
                if (center != null) detectDragGestures { change, _ ->
                    change.consume()
                    val f = change.position - center
                    onRadiusChange(sqrt(f.x * f.x + f.y * f.y))
                }
            }
            .pointerInput(center, radius) {
                detectTapGestures { tap ->
                    if (center != null) {
                        val h = Offset(center.x + radius, center.y)
                        val d = (tap - h).run { sqrt(x * x + y * y) }
                        if (d < 36f) return@detectTapGestures
                    }
                    onTap(tap)
                }
            }
    ) {
        center ?: return@Canvas
        val ring = sampledColor ?: Color.White
        drawCircle(ring.copy(0.20f), radius, center)
        drawCircle(ring, radius, center, style = Stroke(2.5f.dp.toPx()))
        val arm = 10.dp.toPx()
        drawLine(Color.White, Offset(center.x - arm, center.y), Offset(center.x + arm, center.y), 1.5f.dp.toPx())
        drawLine(Color.White, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm), 1.5f.dp.toPx())
        val hp = Offset(center.x + radius, center.y)
        drawCircle(Color.White, 10.dp.toPx(), hp)
        drawCircle(ring, 7.dp.toPx(), hp)
    }
}
