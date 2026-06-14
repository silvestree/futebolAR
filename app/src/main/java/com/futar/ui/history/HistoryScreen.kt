package com.futar.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.futar.FutArApp
import com.futar.data.model.Shot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(navController: NavController) {
    val context = LocalContext.current
    val db      = (context.applicationContext as FutArApp).database
    val shots   by db.shotDao().observeAll().collectAsState(initial = emptyList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Histórico") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier          = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding    = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GoalHeatMap(shots = shots, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
            }

            if (shots.isEmpty()) {
                item {
                    Text(
                        text     = "Nenhum chute registrado ainda.",
                        modifier = Modifier.padding(vertical = 32.dp),
                        color    = Color.Gray
                    )
                }
            } else {
                items(shots) { shot ->
                    ShotRow(shot)
                }
            }
        }
    }
}

@Composable
private fun GoalHeatMap(shots: List<Shot>, modifier: Modifier = Modifier) {
    val GOAL_ASPECT = 7.32f / 2.44f  // standard goal width:height

    // Accumulate heat per cell (30×10 grid)
    val COLS = 30
    val ROWS = 10
    val heat = remember(shots) {
        val grid = Array(ROWS) { FloatArray(COLS) }
        shots.filter { it.scored }.forEach { s ->
            val col = ((s.entryX / 100f) * COLS).toInt().coerceIn(0, COLS - 1)
            val row = (((100f - s.entryY) / 100f) * ROWS).toInt().coerceIn(0, ROWS - 1)
            grid[row][col] += 1f
        }
        val max = grid.maxOf { it.max() }.coerceAtLeast(1f)
        grid.map { row -> row.map { it / max } }
    }

    Column(modifier = modifier) {
        Text(
            text     = "Mapa de Calor dos Gols",
            style    = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(GOAL_ASPECT)
        ) {
            val cellW = size.width / COLS
            val cellH = size.height / ROWS

            // Draw cells
            heat.forEachIndexed { row, rowData ->
                rowData.forEachIndexed { col, value ->
                    if (value > 0f) {
                        val color = heatColor(value)
                        drawRect(
                            color    = color,
                            topLeft  = Offset(col * cellW, row * cellH),
                            size     = Size(cellW, cellH)
                        )
                    }
                }
            }

            // Goal outline
            drawRect(
                color  = Color.White,
                topLeft = Offset(0f, 0f),
                size   = size,
                style  = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
            )

            // Crossbar line (horizontal middle — goals above this count as "upper")
            drawLine(
                color       = Color.White.copy(alpha = 0.3f),
                start       = Offset(0f, size.height / 2),
                end         = Offset(size.width, size.height / 2),
                strokeWidth = 1.dp.toPx()
            )

            // Shot dots
            shots.forEach { s ->
                val cx = (s.entryX / 100f) * size.width
                val cy = ((100f - s.entryY) / 100f) * size.height
                drawCircle(
                    color  = if (s.scored) Color.Yellow else Color.Red,
                    radius = 3.dp.toPx(),
                    center = Offset(cx, cy)
                )
            }
        }
    }
}

private fun heatColor(value: Float): Color {
    return when {
        value < 0.25f -> Color(0xFF0000FF).copy(alpha = value * 4)
        value < 0.5f  -> Color(0xFF00FFFF).copy(alpha = 0.6f + value * 0.4f)
        value < 0.75f -> Color(0xFFFFFF00).copy(alpha = 0.7f + value * 0.3f)
        else          -> Color(0xFFFF0000).copy(alpha = 0.8f + value * 0.2f)
    }
}

@Composable
private fun ShotRow(shot: Shot) {
    val fmt  = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
    val date = remember(shot.timestamp) { fmt.format(Date(shot.timestamp)) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment     = Alignment.CenterVertically
        ) {
            Column {
                Text(date, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                Text(
                    text  = if (shot.scored) "⚽ Gol" else "✗ Defendido",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (shot.scored) Color(0xFF4CAF50) else Color(0xFFF44336)
                )
            }
            Text(
                text  = "${shot.speedKmh.roundToInt()} km/h",
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}
