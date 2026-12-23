package com.myjarvis.assistant.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import com.myjarvis.assistant.core.JarvisRuntimeState

class CameraVisionController(
    private val context: Context,
    private val onJpegFrame: (ByteArray) -> Unit
) {
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var lastSentMs = 0L
    private var useFront = false

    @Volatile
    var isRunning: Boolean = false
        private set

    @SuppressLint("MissingPermission")
    fun start(front: Boolean = false) {
        stop()
        useFront = front
        try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val targetFacing = if (front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
            val camId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == targetFacing
            } ?: cm.cameraIdList.firstOrNull() ?: return

            thread = HandlerThread("JarvisCameraVision").apply { start() }
            handler = Handler(thread!!.looper)

            imageReader = ImageReader.newInstance(640, 480, ImageFormat.JPEG, 2).apply {
                setOnImageAvailableListener({ reader ->
                    val img = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                    try {
                        val now = System.currentTimeMillis()
                        if (now - lastSentMs >= 1300L) {
                            lastSentMs = now
                            val buf = img.planes[0].buffer
                            val bytes = ByteArray(buf.remaining())
                            buf.get(bytes)
                            onJpegFrame(bytes)
                        }
                    } catch (_: Exception) {
                    } finally {
                        img.close()
                    }
                }, handler)
            }

            cm.openCamera(camId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    createCaptureSession(camera)
                }

                override fun onDisconnected(camera: CameraDevice) {
                    stop()
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    Log.e(TAG, "Camera2 error: $error")
                    stop()
                }
            }, handler)

            isRunning = true
            JarvisRuntimeState.setCameraVisionActive(true, front)
        } catch (e: Exception) {
            Log.e(TAG, "Failed starting Camera Vision", e)
            stop()
        }
    }

    private fun createCaptureSession(camera: CameraDevice) {
        val surface = imageReader?.surface ?: return
        try {
            @Suppress("DEPRECATION")
            camera.createCaptureSession(
                listOf(surface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) {
                        session = s
                        try {
                            val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                addTarget(surface)
                                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                set(CaptureRequest.JPEG_QUALITY, 68.toByte())
                            }
                            s.setRepeatingRequest(req.build(), null, handler)
                        } catch (e: Exception) {
                            Log.e(TAG, "Repeating request failed", e)
                        }
                    }

                    override fun onConfigureFailed(s: CameraCaptureSession) {
                        stop()
                    }
                },
                handler
            )
        } catch (e: Exception) {
            Log.e(TAG, "createCaptureSession failed", e)
            stop()
        }
    }

    fun flipCamera() {
        if (isRunning) start(front = !useFront)
    }

    fun stop() {
        isRunning = false
        try {
            session?.close()
            cameraDevice?.close()
            imageReader?.close()
            thread?.quitSafely()
        } catch (_: Exception) {
        }
        session = null
        cameraDevice = null
        imageReader = null
        thread = null
        handler = null
        JarvisRuntimeState.setCameraVisionActive(false, useFront)
    }

    companion object {
        private const val TAG = "CameraVision"
    }
}
