package com.futar.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.futar.FutArApp
import com.futar.processing.FrameAnalyzer
import com.futar.ui.Routes
import com.futar.ui.overlay.ArOverlay
import java.util.concurrent.Executors

private const val FRAME_W = 1280f
private const val FRAME_H = 720f

@Composable
fun CameraScreen(
    navController: NavController,
    viewModel: CameraViewModel
) {
    val context        = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val db             = (context.applicationContext as FutArApp).database

    val frameResult      by viewModel.frameResult.collectAsState()
    val goalCornersFrame by viewModel.goalCornersFrame.collectAsState()
    val isGoalCalibrated by viewModel.isGoalCalibrated.collectAsState()
    val isBallCalibrated by viewModel.isBallCalibrated.collectAsState()
    val shotMarkers      by viewModel.shotMarkers.collectAsState()

    val hasCameraPermission = remember(context) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
    }

    if (!hasCameraPermission) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Permissão de câmera necessária.", color = Color.White)
        }
        return
    }

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { analyzerExecutor.shutdown() } }

    var previewSize by remember { mutableStateOf(IntSize(1, 1)) }

    // Escala e offset FILL_CENTER para converter frame↔tela
    val scale by remember(previewSize) {
        derivedStateOf { maxOf(previewSize.width / FRAME_W, previewSize.height / FRAME_H) }
    }
    val offX by remember(previewSize, scale) {
        derivedStateOf { (previewSize.width - FRAME_W * scale) / 2f }
    }
    val offY by remember(previewSize, scale) {
        derivedStateOf { (previewSize.height - FRAME_H * scale) / 2f }
    }

    // Cantos do gol convertidos para coordenadas de tela
    val goalCornersScreen by remember(goalCornersFrame, scale, offX, offY) {
        derivedStateOf {
            goalCornersFrame.map { Offset(it.x * scale + offX, it.y * scale + offY) }
        }
    }

    Box(Modifier.fillMaxSize()) {

        // ── Camada 1: preview da câmera ──────────────────────────────────────
        AndroidView(
            factory = { ctx ->
                val pv = PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
                ProcessCameraProvider.getInstance(ctx).addListener({
                    val provider = ProcessCameraProvider.getInstance(ctx).get()
                    val preview  = Preview.Builder().build()
                        .also { it.setSurfaceProvider(pv.surfaceProvider) }
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setTargetResolution(Size(FRAME_W.toInt(), FRAME_H.toInt()))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                        .build()
                        .also { ia ->
                            ia.setAnalyzer(analyzerExecutor, FrameAnalyzer { result ->
                                viewModel.onFrameResult(result)
                                if (result.shotState == 2 || result.shotState == 3) {
                                    viewModel.onShotEvent(result, db)
                                }
                            })
                        }
                    try {
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageAnalysis
                        )
                    } catch (e: Exception) {
                        android.util.Log.e("CameraScreen", "Camera bind failed", e)
                    }
                }, ContextCompat.getMainExecutor(ctx))
                pv
            },
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { previewSize = IntSize(it.size.width, it.size.height) }
        )

        // ── Camada 2: overlay AR ──────────────────────────────────────────────
        ArOverlay(
            result      = frameResult,
            goalCorners = goalCornersScreen.takeIf { it.size == 4 },
            shotMarkers = shotMarkers,
            frameScale  = scale,
            frameOffX   = offX,
            frameOffY   = offY,
            modifier    = Modifier.fillMaxSize()
        )

        // ── Camada 3: flash de gol ────────────────────────────────────────────
        val shotState = frameResult?.shotState ?: 0
        if (shotState == 3) {
            Text(
                text     = "⚽  GOL!",
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.headlineSmall,
                color = Color(0xFF66BB6A)
            )
        }

        // ── Camada 4: avisos de calibração ────────────────────────────────────
        Column(
            modifier            = Modifier.align(Alignment.TopStart).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!isGoalCalibrated) StatusBadge("⚠ Gol não calibrado",  Color(0xFFFF9800))
            if (!isBallCalibrated) StatusBadge("⚠ Bola não calibrada", Color(0xFFFF9800))
        }

        // ── Camada 5: legenda dos marcadores (canto inferior esquerdo) ────────
        if (shotMarkers.isNotEmpty()) {
            Column(
                modifier            = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 64.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                LegendItem(Color(0xFF4CAF50), "Gol")
                LegendItem(Color(0xFFFFEB3B), "Trave")
                LegendItem(Color(0xFFF44336), "Fora")
            }
        }

        // ── Camada 6: botões de navegação ─────────────────────────────────────
        Row(
            modifier              = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.4f))
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Button(onClick = { navController.navigate(Routes.CALIBRATION) }) { Text("Calibrar") }
            Button(onClick = { navController.navigate(Routes.SUMMARY) })     { Text("Stats") }
            Button(onClick = { navController.navigate(Routes.HISTORY) })     { Text("Histórico") }
        }
    }
}

@Composable
private fun StatusBadge(text: String, color: Color) {
    Text(
        text     = text,
        modifier = Modifier
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        color = color,
        style = MaterialTheme.typography.labelMedium
    )
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier              = Modifier
            .background(Color.Black.copy(alpha = 0.50f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, androidx.compose.foundation.shape.CircleShape)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}
