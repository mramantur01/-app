@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import com.example.data.firebase.PhotoFile
import com.example.data.firebase.PhotoRef
import com.example.data.firebase.smaller
import com.example.util.nowMillis
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureDevicePositionBack
import platform.AVFoundation.AVCaptureDevicePositionFront
import platform.AVFoundation.AVCaptureDeviceTypeBuiltInWideAngleCamera
import platform.AVFoundation.AVCaptureFlashModeOff
import platform.AVFoundation.AVCaptureFlashModeOn
import platform.AVFoundation.AVCaptureInput
import platform.AVFoundation.AVCapturePhoto
import platform.AVFoundation.AVCapturePhotoCaptureDelegateProtocol
import platform.AVFoundation.AVCapturePhotoOutput
import platform.AVFoundation.AVCapturePhotoSettings
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureSessionPresetPhoto
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.defaultDeviceWithDeviceType
import platform.AVFoundation.fileDataRepresentation
import platform.AVFoundation.requestAccessForMediaType
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSError
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.writeToFile
import platform.QuartzCore.CATransaction
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIView
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue

/** Shows what the camera sees, as large as the view itself. */
private class CameraWindow(session: AVCaptureSession) : UIView(CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    private val picture = AVCaptureVideoPreviewLayer(session = session).apply { videoGravity = AVLayerVideoGravityResizeAspectFill }

    init { layer.addSublayer(picture) }

    override fun layoutSubviews() {
        super.layoutSubviews()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        picture.frame = bounds
        CATransaction.commit()
    }
}

actual class LiveCamera {
    private val session = AVCaptureSession().apply { sessionPreset = AVCaptureSessionPresetPhoto }
    private val output = AVCapturePhotoOutput()
    internal val window: UIView = CameraWindow(session)
    internal var flash = false
    // The phone keeps no hold of who waits for the picture, so it is kept here.
    private var waiting: NSObject? = null

    init { if (session.canAddOutput(output)) session.addOutput(output) }

    internal fun use(front: Boolean) {
        val position = if (front) AVCaptureDevicePositionFront else AVCaptureDevicePositionBack
        val device = AVCaptureDevice.defaultDeviceWithDeviceType(AVCaptureDeviceTypeBuiltInWideAngleCamera, AVMediaTypeVideo, position) ?: return
        val input = AVCaptureDeviceInput.deviceInputWithDevice(device, error = null) ?: return
        session.beginConfiguration()
        session.inputs.forEach { session.removeInput(it as AVCaptureInput) }
        if (session.canAddInput(input)) session.addInput(input)
        session.commitConfiguration()
    }

    // Starting takes a moment, so it is not done on the main thread.
    internal fun start() = background { if (!session.running) session.startRunning() }
    internal fun stop() = background { if (session.running) session.stopRunning() }
    private fun background(work: () -> Unit) = dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) { work() }

    actual fun shoot(name: String, onDone: (PhotoRef?) -> Unit) {
        if (!session.running) return onDone(null)
        val settings = AVCapturePhotoSettings.photoSettings()
        val mode = if (flash) AVCaptureFlashModeOn else AVCaptureFlashModeOff
        if (output.supportedFlashModes.any { (it as? Number)?.toLong() == mode }) settings.flashMode = mode
        val one = OneShot(NSTemporaryDirectory() + "${name}_${nowMillis()}.jpg") { photo -> waiting = null; onDone(photo) }
        waiting = one
        output.capturePhotoWithSettings(settings, delegate = one)
    }
}

private class OneShot(private val path: String, private val onDone: (PhotoRef?) -> Unit) : NSObject(), AVCapturePhotoCaptureDelegateProtocol {
    override fun captureOutput(output: AVCapturePhotoOutput, didFinishProcessingPhoto: AVCapturePhoto, error: NSError?) {
        val photo = if (error != null) null else didFinishProcessingPhoto.fileDataRepresentation()?.let { UIImage.imageWithData(it) }?.smaller(2560.0)
        val saved = photo?.let { UIImageJPEGRepresentation(it, 0.9) }?.writeToFile(path, atomically = true) == true
        dispatch_async(dispatch_get_main_queue()) { onDone(if (saved) PhotoFile(path) else null) }
    }
}

@Composable
actual fun rememberLiveCamera(front: Boolean, flash: Boolean): LiveCamera {
    val camera = remember { LiveCamera() }
    LaunchedEffect(front) { camera.use(front) }
    LaunchedEffect(flash) { camera.flash = flash }
    DisposableEffect(camera) {
        camera.start()
        onDispose { camera.stop() }
    }
    return camera
}

@Composable
actual fun LiveCameraView(camera: LiveCamera, modifier: Modifier) = UIKitView(factory = { camera.window }, modifier = modifier)

@Composable
actual fun rememberCameraPermission(onRefused: () -> Unit): CameraPermission {
    var allowed by remember { mutableStateOf(AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo) == AVAuthorizationStatusAuthorized) }
    val refused = rememberUpdatedState(onRefused)
    return CameraPermission(allowed) {
        AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { ok ->
            dispatch_async(dispatch_get_main_queue()) {
                allowed = ok
                if (!ok) refused.value()
            }
        }
    }
}
