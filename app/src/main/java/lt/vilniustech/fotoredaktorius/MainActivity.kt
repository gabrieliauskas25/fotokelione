package lt.vilniustech.fotoredaktorius

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import lt.vilniustech.fotoredaktorius.camera.CameraScreen
import lt.vilniustech.fotoredaktorius.camera.ReviewScreen
import lt.vilniustech.fotoredaktorius.editor.EditorScreen
import lt.vilniustech.fotoredaktorius.history.HistoryScreen

/*
 * ============================================================================
 *  MainActivity.kt – PROGRAMĖLĖS PRADŽIA
 * ============================================================================
 *  App() pagal vm.screen parodo vieną iš ekranų:
 *    CAMERA  → kamera              (CameraScreen)
 *    REVIEW  → nuotraukos peržiūra (ReviewScreen)
 *    EDITOR  → redaktorius         (EditorScreen)
 *    HISTORY → istorija            (HistoryScreen)
 * ============================================================================
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = AppColors) {
                Surface { App() }
            }
        }
    }
}

/** Tamsi tema – kameros programėlėms įprasta. */
internal val AppColors = darkColorScheme(
    primary = Color(0xFFFF8A65),
    onPrimary = Color(0xFF3E1200),
    secondary = Color(0xFFB39DDB),
    background = Color(0xFF15111C),
    surface = Color(0xFF15111C),
    surfaceContainer = Color(0xFF221C2C),
)

@Composable
fun App(vm: PhotoViewModel = viewModel()) {
    // Telefono „atgal“ mygtukas grąžina į kamerą
    BackHandler(enabled = vm.screen != Screen.CAMERA) { vm.backToCamera() }

    when (vm.screen) {
        Screen.CAMERA -> CameraScreen(onCaptured = vm::onCaptured, onOpenHistory = vm::openHistory)
        Screen.REVIEW -> vm.photo?.let { ReviewScreen(it, onRetake = vm::backToCamera, onConfirm = vm::confirmPhoto) }
        Screen.EDITOR -> EditorScreen(vm)
        Screen.HISTORY -> HistoryScreen(vm, onBack = vm::backToCamera)
    }
}
