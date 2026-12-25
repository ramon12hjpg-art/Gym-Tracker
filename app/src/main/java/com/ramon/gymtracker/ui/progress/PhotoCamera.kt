package com.ramon.gymtracker.ui.progress

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.ramon.gymtracker.data.PhotoStorage
import com.ramon.gymtracker.data.db.PhotoDao
import com.ramon.gymtracker.data.db.PhotoEntity
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.theme.Green
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

class PhotoCameraViewModel(
    private val photoDao: PhotoDao,
    private val photoStorage: PhotoStorage,
    private val cacheDir: File,
) : ViewModel() {
    /** Foto más reciente, para usarla de guía semitransparente. */
    val lastPhoto: StateFlow<File?> = photoDao.observeAll()
        .map { photos -> photos.firstOrNull()?.let { photoStorage.fileFor(it.fileName) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Archivo temporal de la toma; vive en cache y se borra al guardar, repetir o salir. */
    fun newCaptureFile(): File =
        File(cacheDir, CAMERA_CACHE).apply { mkdirs() }.resolve("toma-${System.currentTimeMillis()}.jpg")

    fun discard(path: String?) {
        path?.let { File(it).delete() }
    }

    fun showError(text: String?) { _error.value = text }

    /** Guarda la toma como foto de progreso (reducida, en filesDir/photos) y avisa al terminar. */
    fun save(path: String, onSaved: () -> Unit) {
        if (_saving.value) return
        _saving.value = true
        viewModelScope.launch {
            val file = File(path)
            runCatching {
                val fileName = photoStorage.importFromUri(Uri.fromFile(file))
                photoDao.insert(PhotoEntity(fileName = fileName, date = LocalDate.now().toEpochDay()))
            }.onSuccess {
                file.delete()
                onSaved()
            }.onFailure {
                _error.value = "No se pudo guardar la foto"
            }
            _saving.value = false
        }
    }

    override fun onCleared() {
        // Tomas que no se guardaron (solo de cache; nunca toca filesDir).
        File(cacheDir, CAMERA_CACHE).deleteRecursively()
    }

    private companion object {
        const val CAMERA_CACHE = "camera"
    }
}

private fun Context.hasCameraPermission() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** Cámara para fotos de progreso: pide permiso, muestra la foto anterior como guía y tiene temporizador. */
@Composable
fun PhotoCameraScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val viewModel = appViewModel { c, _ -> PhotoCameraViewModel(c.database.photoDao(), c.photoStorage, context.cacheDir) }
    var hasPermission by remember { mutableStateOf(context.hasCameraPermission()) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    var permanentlyDenied by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        // Si Android ya no mostrará el diálogo, solo queda activarlo desde los ajustes del teléfono.
        permanentlyDenied = !granted && (context as? Activity)
            ?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false
    }
    // Al volver de los ajustes del teléfono, revisa otra vez.
    LifecycleResumeEffect(Unit) {
        hasPermission = context.hasCameraPermission()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        if (!hasPermission && !askedOnce) {
            askedOnce = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Scaffold(
        topBar = { GymTopBar("Tomar foto", onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (hasPermission) {
                CameraContent(viewModel, onSaved = onBack)
            } else {
                PermissionRequest(
                    permanentlyDenied = permanentlyDenied,
                    onRequest = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    onOpenSettings = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun PermissionRequest(permanentlyDenied: Boolean, onRequest: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(16.dp))
        Text("Permiso de cámara", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            if (permanentlyDenied) {
                "El permiso de cámara está desactivado. Actívalo en los ajustes del teléfono, en Permisos › Cámara."
            } else {
                "Gym Tracker usa la cámara solo para tus fotos de progreso. Las fotos se guardan únicamente en este teléfono."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        if (permanentlyDenied) {
            Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) { Text("Abrir ajustes del teléfono") }
        } else {
            Button(onClick = onRequest, modifier = Modifier.fillMaxWidth()) { Text("Permitir cámara") }
        }
    }
}

private val timerOptions = listOf(0, 3, 10)

@Composable
private fun CameraContent(viewModel: PhotoCameraViewModel, onSaved: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val lastPhoto by viewModel.lastPhoto.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    var useFront by rememberSaveable { mutableStateOf(false) }
    var showGuide by rememberSaveable { mutableStateOf(true) }
    var timerSeconds by rememberSaveable { mutableIntStateOf(0) }
    var capturedPath by rememberSaveable { mutableStateOf<String?>(null) }
    var countdown by remember { mutableIntStateOf(0) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var hasFront by remember { mutableStateOf(false) }
    var hasBack by remember { mutableStateOf(false) }

    // 4:3 en vertical, igual que la foto guardada, para que lo que ves sea lo que se guarda.
    val resolution = remember {
        ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()
    }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(resolution)
            .build()
    }

    DisposableEffect(useFront, capturedPath == null) {
        var provider: ProcessCameraProvider? = null
        if (capturedPath == null) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                val p = runCatching { future.get() }.getOrNull() ?: return@addListener viewModel.showError("No se pudo abrir la cámara")
                provider = p
                hasFront = runCatching { p.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
                hasBack = runCatching { p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
                val front = if (useFront) hasFront || !hasBack else !hasBack
                val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val preview = Preview.Builder().setResolutionSelector(resolution).build()
                    .also { it.setSurfaceProvider(previewView.surfaceProvider) }
                runCatching {
                    p.unbindAll()
                    p.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                }.onFailure { viewModel.showError("No se pudo abrir la cámara") }
                    .onSuccess { viewModel.showError(null) }
            }, ContextCompat.getMainExecutor(context))
        }
        onDispose { provider?.unbindAll() }
    }

    fun takePicture() {
        val file = viewModel.newCaptureFile()
        val metadata = ImageCapture.Metadata().apply { isReversedHorizontal = useFront }
        val options = ImageCapture.OutputFileOptions.Builder(file).setMetadata(metadata).build()
        capturing = true
        imageCapture.takePicture(options, ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                capturing = false
                capturedPath = file.path
            }

            override fun onError(exception: ImageCaptureException) {
                capturing = false
                file.delete()
                viewModel.showError("No se pudo tomar la foto")
            }
        })
    }

    fun onShutter() {
        when {
            countdownJob?.isActive == true -> { countdownJob?.cancel(); countdown = 0 }
            capturing -> Unit
            timerSeconds == 0 -> takePicture()
            else -> countdownJob = scope.launch {
                for (s in timerSeconds downTo 1) { countdown = s; delay(1_000) }
                countdown = 0
                takePicture()
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .weight(1f, fill = false)
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            val captured = capturedPath
            if (captured != null) {
                AsyncImage(
                    model = File(captured),
                    contentDescription = "Foto tomada",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                val guide = lastPhoto
                if (showGuide && guide != null) {
                    AsyncImage(
                        model = guide,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().alpha(0.35f),
                    )
                }
                if (countdown > 0) {
                    Text("$countdown", fontSize = 96.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            error ?: when {
                capturedPath != null -> "¿Te gusta cómo quedó?"
                showGuide && lastPhoto != null -> "Alinea tu cuerpo con la foto anterior"
                else -> "Usa la misma luz y distancia cada vez"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        if (capturedPath != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { viewModel.discard(capturedPath); capturedPath = null },
                    enabled = !saving,
                    modifier = Modifier.weight(1f),
                ) { Text("Repetir") }
                Button(
                    onClick = { capturedPath?.let { viewModel.save(it, onSaved) } },
                    enabled = !saving,
                    modifier = Modifier.weight(1f),
                ) { Text(if (saving) "Guardando…" else "Guardar") }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                CameraOption(
                    icon = if (timerSeconds == 0) Icons.Rounded.TimerOff else Icons.Rounded.Timer,
                    label = if (timerSeconds == 0) "Sin temporizador" else "$timerSeconds s",
                    onClick = { timerSeconds = timerOptions[(timerOptions.indexOf(timerSeconds) + 1) % timerOptions.size] },
                )
                if (lastPhoto != null) {
                    CameraOption(
                        icon = if (showGuide) Icons.Rounded.Layers else Icons.Rounded.LayersClear,
                        label = if (showGuide) "Guía activa" else "Sin guía",
                        onClick = { showGuide = !showGuide },
                    )
                }
                if (hasFront && hasBack) {
                    CameraOption(
                        icon = Icons.Rounded.Cameraswitch,
                        label = if (useFront) "Frontal" else "Trasera",
                        onClick = { useFront = !useFront },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .padding(bottom = 24.dp)
                    .size(76.dp)
                    .border(4.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(if (countdown > 0) MaterialTheme.colorScheme.error else Green)
                    .clickable(onClickLabel = if (countdown > 0) "Cancelar" else "Tomar foto") { onShutter() },
            )
        }
    }
}

@Composable
private fun CameraOption(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
        IconButton(onClick = onClick) { Icon(icon, contentDescription = label) }
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
