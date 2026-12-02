package dev.troupe.android.pairing

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import dev.troupe.android.R
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.ui.GlassRadius
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.glass

/**
 * Reads the pairing QR code. Asks for the camera with a rationale first; when access is
 * refused it offers to allow it again (in Settings once Android stops asking) or to paste instead.
 */
@Composable
fun QrScanner(onResult: (String) -> Unit, onUsePaste: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var granted by remember { mutableStateOf(context.hasCameraPermission()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        denied = !ok
    }
    // Access granted in Settings shows up when the user comes back.
    LifecycleResumeEffect(Unit) {
        granted = context.hasCameraPermission()
        onPauseOrDispose {}
    }

    if (granted) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CameraPreview(onResult = onResult, onUsePaste = onUsePaste)
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScanText(stringResource(R.string.pair_scan_rationale))
        if (denied) {
            ScanText(stringResource(R.string.pair_scan_denied))
        }
        TroupeButton(
            text = stringResource(R.string.pair_scan_allow),
            onClick = {
                val systemWillAsk = activity == null ||
                    ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
                if (denied && !systemWillAsk) context.openAppSettings() else request.launch(Manifest.permission.CAMERA)
            },
            minHeight = 52.dp,
            modifier = Modifier.fillMaxWidth(),
        )
        UsePasteButton(onUsePaste)
    }
}

/** CameraX preview with ML Kit's bundled barcode model, limited to QR codes. */
@Composable
private fun CameraPreview(onResult: (String) -> Unit, onUsePaste: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(onResult)
    val previewView = remember { PreviewView(context) }
    val description = stringResource(R.string.pair_scan_preview_description)
    var cameraUnavailable by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build(),
        )
        val executor = ContextCompat.getMainExecutor(context)
        val sightings = QrSightings()
        var disposed = false
        val controller = runCatching {
            LifecycleCameraController(context).apply {
                setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
                setImageAnalysisAnalyzer(
                    executor,
                    MlKitAnalyzer(listOf(scanner), ImageAnalysis.COORDINATE_SYSTEM_ORIGINAL, executor) { result ->
                        sightings.next(result.getValue(scanner)?.firstNotNullOfOrNull { it.rawValue })?.let { latest(it) }
                    },
                )
            }
        }.onFailure {
            cameraUnavailable = true
        }.getOrNull()

        if (controller != null) {
            controller.initializationFuture.addListener(
                {
                    if (disposed) return@addListener
                    val ok = runCatching {
                        controller.initializationFuture.get()
                        val hasBack = controller.hasCamera(androidx.camera.core.CameraSelector.DEFAULT_BACK_CAMERA)
                        val hasFront = controller.hasCamera(androidx.camera.core.CameraSelector.DEFAULT_FRONT_CAMERA)
                        if (!hasBack && hasFront) {
                            controller.cameraSelector = androidx.camera.core.CameraSelector.DEFAULT_FRONT_CAMERA
                        }
                        if (hasBack || hasFront) {
                            controller.bindToLifecycle(lifecycleOwner)
                            true
                        } else {
                            false
                        }
                    }.getOrDefault(false)
                    if (ok) {
                        previewView.controller = controller
                    } else {
                        previewView.controller = null
                        controller.unbind()
                        cameraUnavailable = true
                    }
                },
                executor,
            )
        }
        onDispose {
            disposed = true
            previewView.controller = null
            controller?.unbind()
            scanner.close()
        }
    }

    if (cameraUnavailable) {
        ScanText(stringResource(R.string.pair_scan_unavailable))
        UsePasteButton(onUsePaste)
        return
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .glass(GlassRadius.Group, highlight = false)
            .semantics { contentDescription = description },
    )
    ScanText(stringResource(R.string.pair_scan_hint))
}

@Composable
private fun ScanText(text: String) {
    Text(text, style = TroupeTheme.typography.bodyMedium, color = TroupeTheme.palette.muted)
}

@Composable
private fun UsePasteButton(onUsePaste: () -> Unit) {
    TroupeButton(
        text = stringResource(R.string.pair_scan_use_paste),
        onClick = onUsePaste,
        variant = TroupeButtonVariant.Secondary,
        minHeight = 52.dp,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * The analyzer sees the same code every frame: hand each value over once while it stays in view.
 * A frame without a code resets that, so pointing at the same code again (after a failed pairing) retries.
 */
internal class QrSightings {
    private var last: String? = null

    /** The value to hand over for this frame's [value], or `null`. */
    fun next(value: String?): String? {
        val fresh = value?.takeIf { it != last }
        last = value
        return fresh
    }
}

private fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
