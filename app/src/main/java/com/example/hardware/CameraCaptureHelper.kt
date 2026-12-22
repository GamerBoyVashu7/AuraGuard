package com.example.hardware

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Base64
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

object CameraCaptureHelper {
    private const val TAG = "CameraCaptureHelper"

    suspend fun captureSingleFrameBase64(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        useFrontCamera: Boolean = true
    ): Result<String> = suspendCancellableCoroutine { cont ->
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener(
            {
                try {
                    val provider = cameraProviderFuture.get()
                    val imageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()

                    val preferredSelector = if (useFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    val selector = if (provider.hasCamera(preferredSelector)) {
                        preferredSelector
                    } else if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    } else {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    }

                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, imageCapture)

                    imageCapture.takePicture(
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: ImageProxy) {
                                try {
                                    val b64 = imageProxyToCompressedBase64(image)
                                    image.close()
                                    provider.unbindAll()
                                    if (cont.isActive) cont.resume(Result.success(b64))
                                } catch (e: Exception) {
                                    image.close()
                                    provider.unbindAll()
                                    if (cont.isActive) cont.resume(Result.failure(e))
                                }
                            }

                            override fun onError(exception: ImageCaptureException) {
                                Log.e(TAG, "CameraX capture failed", exception)
                                provider.unbindAll()
                                if (cont.isActive) cont.resume(Result.failure(exception))
                            }
                        }
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "CameraX binding failed", e)
                    if (cont.isActive) cont.resume(Result.failure(e))
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun imageProxyToCompressedBase64(image: ImageProxy): String {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val rawBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalStateException("Failed to decode camera frame")

        val rotation = image.imageInfo.rotationDegrees.toFloat()
        val matrix = Matrix().apply { postRotate(rotation) }
        val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
        val maxDim = 480f
        val scale = minOf(maxDim / rotated.width, maxDim / rotated.height, 1f)
        val scaled = Bitmap.createScaledBitmap(
            rotated,
            (rotated.width * scale).toInt().coerceAtLeast(1),
            (rotated.height * scale).toInt().coerceAtLeast(1),
            true
        )

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 72, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
