package eyeaccess.spike.cameraprobe

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import java.util.concurrent.Executor

/**
 * The camera probe's one measurement (ADR-045, TEST_PLAN TP-SPIKE-04): open the front camera,
 * count the frames it delivers for [countMillis], close it, and describe what happened in one
 * line of `key=value` pairs, for example `outcome=frames count=88 opened=true importance=125`.
 *
 * Each frame is closed as soon as it arrives, without reading it: nothing of the image is kept,
 * logged or sent. The line holds only the outcome, a frame count, an error code and the
 * process's importance, which helps to read the result.
 *
 * Outcomes: `frames` (at least one frame), `no-frames`, `refused` (with the camera's own error
 * or exception), `no-front-camera`, `no-permission` and `timeout`.
 */
internal class FrameProbe(private val context: Context, private val countMillis: Long = COUNT_MILLIS) {

    private val thread = HandlerThread("camera-probe").apply { start() }
    private val handler = Handler(thread.looper)
    private val executor = Executor { command -> handler.post(command) }
    private var onDone: ((String) -> Unit)? = null
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    private var opened = false
    private var counting = false
    private var frames = 0
    private var done = false

    /** Runs the measurement on its own thread and calls [onDone] once, on that thread. */
    fun start(onDone: (String) -> Unit) {
        this.onDone = onDone
        handler.post { open() }
        handler.postDelayed({ finish("outcome=timeout") }, countMillis + OPEN_TIMEOUT_MILLIS)
    }

    private fun open() {
        if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            finish("outcome=no-permission")
            return
        }
        val manager = context.getSystemService(CameraManager::class.java)
        if (manager == null) {
            finish("outcome=no-front-camera detail=no-camera-service")
            return
        }
        try {
            val id = manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
            }
            if (id == null) {
                finish("outcome=no-front-camera")
                return
            }
            val size = smallSize(manager.getCameraCharacteristics(id))
            val frameReader = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, MAX_IMAGES)
            reader = frameReader
            frameReader.setOnImageAvailableListener({ source ->
                // Closed at once, unread: only the count is kept.
                source.acquireLatestImage()?.close()
                if (counting) frames++
            }, handler)
            manager.openCamera(id, DeviceCallback(), handler)
        } catch (refused: CameraAccessException) {
            finish("outcome=refused detail=access-exception-${refused.reason}")
        } catch (_: SecurityException) {
            finish("outcome=refused detail=security-exception")
        } catch (_: IllegalArgumentException) {
            finish("outcome=refused detail=illegal-argument")
        }
    }

    private inner class DeviceCallback : CameraDevice.StateCallback() {
        override fun onOpened(camera: CameraDevice) {
            device = camera
            opened = true
            if (done) {
                camera.close()
                return
            }
            configure(camera)
        }

        override fun onDisconnected(camera: CameraDevice) {
            camera.close()
            finish("outcome=refused detail=disconnected")
        }

        override fun onError(camera: CameraDevice, error: Int) {
            camera.close()
            finish("outcome=refused detail=device-error-$error")
        }
    }

    private fun configure(camera: CameraDevice) {
        val surface = reader?.surface ?: return finish("outcome=refused detail=no-reader")
        val callback = object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(configured: CameraCaptureSession) {
                session = configured
                try {
                    val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(surface) }.build()
                    configured.setRepeatingRequest(request, null, handler)
                    counting = true
                    handler.postDelayed({ finishCounting() }, countMillis)
                } catch (refused: CameraAccessException) {
                    finish("outcome=refused detail=request-exception-${refused.reason}")
                } catch (_: IllegalStateException) {
                    finish("outcome=refused detail=request-closed")
                }
            }

            override fun onConfigureFailed(failed: CameraCaptureSession) {
                finish("outcome=refused detail=configure-failed")
            }
        }
        try {
            camera.createCaptureSession(
                SessionConfiguration(SessionConfiguration.SESSION_REGULAR, listOf(OutputConfiguration(surface)), executor, callback),
            )
        } catch (refused: CameraAccessException) {
            finish("outcome=refused detail=session-exception-${refused.reason}")
        } catch (_: IllegalStateException) {
            finish("outcome=refused detail=session-closed")
        }
    }

    private fun finishCounting() {
        counting = false
        finish(if (frames > 0) "outcome=frames count=$frames" else "outcome=no-frames")
    }

    private fun finish(line: String) {
        if (done) return
        done = true
        counting = false
        session?.close()
        device?.close()
        reader?.close()
        val state = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(state)
        val callback = onDone
        onDone = null
        // Ends the thread once this message has been handled.
        thread.quitSafely()
        callback?.invoke("$line opened=$opened importance=${state.importance}")
    }

    private fun smallSize(characteristics: CameraCharacteristics): Size {
        val sizes = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?.getOutputSizes(ImageFormat.YUV_420_888)
            .orEmpty()
        return sizes.filter { it.width >= MIN_WIDTH }.minByOrNull { it.width * it.height }
            ?: sizes.minByOrNull { it.width * it.height }
            ?: Size(DEFAULT_WIDTH, DEFAULT_HEIGHT)
    }

    private companion object {
        const val COUNT_MILLIS = 3_000L
        const val OPEN_TIMEOUT_MILLIS = 6_000L
        const val MAX_IMAGES = 2
        const val MIN_WIDTH = 320
        const val DEFAULT_WIDTH = 640
        const val DEFAULT_HEIGHT = 480
    }
}
