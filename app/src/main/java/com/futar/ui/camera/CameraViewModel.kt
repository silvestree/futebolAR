package com.futar.ui.camera

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.futar.data.db.AppDatabase
import com.futar.data.model.Shot
import com.futar.processing.NativeProcessor
import com.futar.ui.ShotMarker
import com.futar.ui.ShotType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class CameraViewModel : ViewModel() {

    val frameResult: MutableStateFlow<NativeProcessor.FrameResult?> = MutableStateFlow(null)

    /** Cantos do gol em coordenadas do frame (0..frameW, 0..frameH). */
    val goalCornersFrame: MutableStateFlow<List<Offset>> = MutableStateFlow(emptyList())

    val isGoalCalibrated: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val isBallCalibrated: MutableStateFlow<Boolean> = MutableStateFlow(false)

    /** Todos os chutes da sessão para exibir no overlay. */
    val shotMarkers: MutableStateFlow<List<ShotMarker>> = MutableStateFlow(emptyList())

    fun onFrameResult(result: NativeProcessor.FrameResult) {
        frameResult.value = result
    }

    fun onGoalCalibratedWithFrameCorners(frameCorners: List<Offset>) {
        goalCornersFrame.value = frameCorners
        NativeProcessor.nativeSetGoalCorners(
            frameCorners.flatMap { listOf(it.x, it.y) }.toFloatArray()
        )
        isGoalCalibrated.value = true
    }

    fun onBallCalibrated() {
        isBallCalibrated.value = true
    }

    fun onShotEvent(result: NativeProcessor.FrameResult, db: AppDatabase) {
        // Classifica o chute pelo resultado e pela posição de entrada
        val type = classifyShotType(result)

        // Adiciona marcador visual se temos uma posição válida
        if (type != null) {
            shotMarkers.value = shotMarkers.value + ShotMarker(result.entryX, result.entryY, type)
        }

        // Salva no banco somente quando temos posição de entrada
        if (result.entryX >= 0f) {
            viewModelScope.launch {
                db.shotDao().insert(
                    Shot(
                        timestamp = System.currentTimeMillis(),
                        entryX    = result.entryX,
                        entryY    = result.entryY,
                        speedKmh  = result.speedKmh,
                        quadrant  = computeQuadrant(result.entryX, result.entryY),
                        scored    = result.shotState == 3
                    )
                )
            }
        }

        // Sempre reseta o estado nativo para aceitar o próximo chute
        NativeProcessor.nativeResetShot()
    }

    private fun classifyShotType(result: NativeProcessor.FrameResult): ShotType? {
        return when {
            result.shotState == 3 ->
                ShotType.GOL                           // bola entrou no gol

            result.entryX in -5f..105f &&
            result.entryY in -5f..105f ->
                ShotType.TRAVE                         // muito perto do gol mas não entrou

            result.entryX >= -200f ->
                ShotType.FORA                          // posição válida mas fora do gol

            else -> null                               // sem posição — não exibe marcador
        }
    }

    private fun computeQuadrant(x: Float, y: Float): Int {
        val col = when { x < 33.3f -> 0; x < 66.6f -> 1; else -> 2 }
        val row = if (y > 50f) 0 else 1
        return row * 3 + col + 1
    }
}
