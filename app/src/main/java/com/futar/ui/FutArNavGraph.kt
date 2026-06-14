package com.futar.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.futar.ui.camera.CameraScreen
import com.futar.ui.camera.CameraViewModel
import com.futar.ui.calibration.CalibrationScreen
import com.futar.ui.history.HistoryScreen
import com.futar.ui.summary.SummaryScreen

object Routes {
    const val CAMERA      = "camera"
    const val CALIBRATION = "calibration"
    const val SUMMARY     = "summary"
    const val HISTORY     = "history"
}

@Composable
fun FutArNavGraph(navController: NavHostController) {
    // Scoped to Activity → mesmo ViewModel em todas as telas
    val cameraViewModel: CameraViewModel = viewModel(
        viewModelStoreOwner = LocalContext.current as ComponentActivity
    )

    NavHost(navController = navController, startDestination = Routes.CAMERA) {
        composable(Routes.CAMERA)      { CameraScreen(navController, cameraViewModel) }
        composable(Routes.CALIBRATION) { CalibrationScreen(navController, cameraViewModel) }
        composable(Routes.SUMMARY)     { SummaryScreen(navController) }
        composable(Routes.HISTORY)     { HistoryScreen(navController) }
    }
}
