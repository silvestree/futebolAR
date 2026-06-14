package com.futar.ui.summary

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.futar.FutArApp
import com.futar.data.model.Shot
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(navController: NavController) {
    val context = LocalContext.current
    val db      = (context.applicationContext as FutArApp).database

    val shots by db.shotDao().observeAll().collectAsState(initial = emptyList())

    val totalShots = shots.size
    val totalGoals = shots.count { it.scored }
    val conversion = if (totalShots > 0) (totalGoals.toFloat() / totalShots * 100).roundToInt() else 0
    val topSpeed   = shots.maxOfOrNull { it.speedKmh } ?: 0f

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Estatísticas") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            StatCard(label = "Chutes",          value = totalShots.toString())
            StatCard(label = "Gols",            value = totalGoals.toString())
            StatCard(label = "Conversão",        value = "$conversion%")
            StatCard(label = "Velocidade máx.", value = "${topSpeed.roundToInt()} km/h")

            if (shots.isEmpty()) {
                Text(
                    text     = "Nenhum chute registrado ainda.",
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    color    = Color.Gray
                )
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment     = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(value, style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold)
        }
    }
}
