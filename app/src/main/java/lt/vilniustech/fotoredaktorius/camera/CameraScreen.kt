package lt.vilniustech.fotoredaktorius.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import lt.vilniustech.fotoredaktorius.prepareCaptured

/*
 * ============================================================================
 *  CameraScreen.kt – KAMERA (valdoma iš MŪSŲ programėlės, CameraX)
 * ============================================================================
 *  1. Paprašome leidimo naudoti kamerą (CAMERA).
 *  2. PreviewView rodo gyvą kameros vaizdą (Preview „use case“).
 *  3. Paspaudus apvalų mygtuką – ImageCapture.takePicture() padaro nuotrauką.
 *  4. Nuotrauka pasukama / apverčiama (prepareCaptured) ir perduodama toliau.
 *
 *  ReviewScreen – padarytos nuotraukos peržiūra: „Iš naujo“ arba „Patvirtinti“.
 * ============================================================================
 */

@Composable
fun CameraScreen(onCaptured: (Bitmap) -> Unit, onOpenHistory: () -> Unit) {
    val context = LocalContext.current

    // ---------- 1. LEIDIMAS NAUDOTI KAMERĄ ----------
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
    }
    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    if (!hasPermission) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
        ) {
            Text("Programėlei reikia leidimo naudoti kamerą", textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Leisti") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onOpenHistory) { Text("Nuotraukų istorija") }
        }
        return
    }

    CameraPreview(onCaptured, onOpenHistory)
}

@Composable
private fun CameraPreview(onCaptured: (Bitmap) -> Unit, onOpenHistory: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var useFrontCamera by rememberSaveable { mutableStateOf(true) } // selfie – priekinė kamera

    // ---------- 2. CAMERAX ----------
    // PreviewView – Android vaizdas, kuriame rodomas kameros vaizdas
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    // ImageCapture – „use case“, kuris daro nuotraukas
    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    }

    // Kai pasikeičia kamera (priekinė / galinė) – prijungiame iš naujo
    DisposableEffect(useFrontCamera) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val selector = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            try {
                provider.unbindAll()
                // bindToLifecycle – kamera pati išsijungia, kai programėlė paslepiama
                provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
            } catch (e: Exception) {
                Toast.makeText(context, "Šios kameros nepavyko įjungti", Toast.LENGTH_SHORT).show()
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { if (providerFuture.isDone) providerFuture.get().unbindAll() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // AndroidView – Compose ekrane parodo seną Android View (PreviewView)
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

        // Viršuje – istorijos mygtukas
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(12.dp),
        ) {
            FilledIconButton(
                onClick = onOpenHistory,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Black.copy(alpha = 0.5f)),
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = "Nuotraukų istorija", tint = Color.White)
            }
        }

        // Apačioje – fotografavimo ir kameros keitimo mygtukai
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(bottom = 24.dp),
        ) {
            Spacer(Modifier.size(56.dp))
            // ---------- 3. FOTOGRAFUOTI ----------
            Box(
                Modifier
                    .size(80.dp)
                    .border(4.dp, Color.White, CircleShape)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(onClickLabel = "Fotografuoti") {
                        takePhoto(context, imageCapture, mirror = useFrontCamera, onCaptured)
                    },
            )
            FilledIconButton(
                onClick = { useFrontCamera = !useFrontCamera },
                modifier = Modifier.size(56.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Black.copy(alpha = 0.5f)),
            ) {
                Icon(Icons.Filled.Cameraswitch, contentDescription = "Keisti kamerą", tint = Color.White)
            }
        }
    }
}

/**
 * ImageCapture.takePicture – padaro nuotrauką ir grąžina ją ATMINTYJE (ImageProxy).
 * image.toBitmap() paverčia ją Bitmap, rotationDegrees pasako, kiek pasukti.
 */
private fun takePhoto(
    context: android.content.Context,
    imageCapture: ImageCapture,
    mirror: Boolean,
    onCaptured: (Bitmap) -> Unit,
) {
    imageCapture.takePicture(
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val bitmap = image.toBitmap()
                val rotation = image.imageInfo.rotationDegrees
                image.close() // būtina atlaisvinti kameros buferį
                onCaptured(prepareCaptured(bitmap, rotation, mirror))
            }

            override fun onError(exception: ImageCaptureException) {
                Toast.makeText(context, "Nepavyko nufotografuoti", Toast.LENGTH_SHORT).show()
            }
        },
    )
}

/** PERŽIŪRA: padaryta nuotrauka + „Fotografuoti iš naujo“ / „Patvirtinti“. */
@Composable
fun ReviewScreen(photo: Bitmap, onRetake: () -> Unit, onConfirm: () -> Unit) {
    val image = remember(photo) { photo.asImageBitmap() }
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding(),
    ) {
        Image(
            bitmap = image,
            contentDescription = "Padaryta nuotrauka",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            OutlinedButton(onClick = onRetake, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Iš naujo")
            }
            Button(onClick = onConfirm, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Check, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Patvirtinti")
            }
        }
        Text(
            "Patvirtinus atsidarys redaktorius",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        )
    }
}
