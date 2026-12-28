package dev.glance.app.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.display.DisplayManager
import android.util.Size
import android.view.Display
import android.view.Surface
import androidx.annotation.MainThread
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import dev.glance.protocol.MAX_FRAME
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One foreground viewer. The caller checks local consent and camera permission before each
 * request and calls [stop] when the viewer leaves or its lease expires. No frame is retained
 * between requests. A new lens always gets a separate analyzer and response slot.
 */
internal class CameraFrames(context: Context, private val owner: LifecycleOwner) {
    private val app = context.applicationContext
    private val worker = Dispatchers.Default.asExecutor()
    private val observer = object : DefaultLifecycleObserver {
        override fun onPause(owner: LifecycleOwner) = stop()
    }
    private var request: Job? = null
    private var session: Session? = null

    /** Returns the next upright JPEG. Concurrent requests are rejected instead of queued. */
    @MainThread
    suspend fun frame(front: Boolean): ByteArray {
        check(request == null) { "Camera request in progress" }
        check(owner.lifecycle.currentState == Lifecycle.State.RESUMED)
        if (session?.front != front) release()
        var current: Job? = null
        var delivered = false
        try {
            val bytes = withTimeoutOrNull(3_800L) {
                current = currentCoroutineContext().job
                request = current
                owner.lifecycle.addObserver(observer)
                val active = session ?: open(front)
                active.analysis.targetRotation = displayRotation()
                val next = CompletableDeferred<ByteArray>(current)
                check(active.waiter.compareAndSet(null, next))
                next.await()
            } ?: throw IOException("Camera timed out")
            currentCoroutineContext().ensureActive()
            check(current === request && owner.lifecycle.currentState == Lifecycle.State.RESUMED)
            delivered = true
            return bytes
        } finally {
            if (request === current) {
                request = null
                if (!delivered) release()
            }
        }
    }

    /** Cancels initialization or capture and unbinds only this viewer's use case. */
    @MainThread
    fun stop() {
        val pending = request
        request = null
        try {
            release()
        } finally {
            pending?.cancel()
        }
    }

    private fun release() {
        owner.lifecycle.removeObserver(observer)
        val old = session ?: return
        session = null
        old.analysis.clearAnalyzer()
        old.provider.unbind(old.analysis)
    }

    private fun displayRotation() =
        app.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
            ?: Surface.ROTATION_0

    private suspend fun open(front: Boolean): Session {
        val provider = ProcessCameraProvider.awaitInstance(app)
        currentCoroutineContext().ensureActive()
        check(owner.lifecycle.currentState == Lifecycle.State.RESUMED)
        val lens = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val resolution = ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
            )
            .setResolutionFilter { sizes, _ -> sizes.filter { maxOf(it.width, it.height) <= 1280 } }
            .build()
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(resolution)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setTargetRotation(displayRotation())
            .build()
        val opened = Session(front, provider, analysis)
        session = opened
        analysis.setAnalyzer(worker, opened::analyze)
        provider.bindToLifecycle(owner, lens, analysis)
        return opened
    }

    private class Session(
        val front: Boolean,
        val provider: ProcessCameraProvider,
        val analysis: ImageAnalysis,
    ) {
        val waiter = AtomicReference<CompletableDeferred<ByteArray>?>()

        fun analyze(image: ImageProxy) {
            try {
                val next = waiter.getAndSet(null) ?: return
                if (!next.isActive) return
                try {
                    next.complete(image.jpeg())
                } catch (error: Exception) {
                    next.completeExceptionally(error)
                }
            } finally {
                image.close()
            }
        }
    }
}

private fun ImageProxy.jpeg(): ByteArray {
    val source = toBitmap()
    try {
        val scale = minOf(1f, 640f / maxOf(source.width, source.height))
        val transform = Matrix().apply {
            setScale(scale, scale)
            postRotate(imageInfo.rotationDegrees.toFloat())
        }
        val upright = Bitmap.createBitmap(source, 0, 0, source.width, source.height, transform, true)
        try {
            val buffer = ByteArrayOutputStream(64 * 1024)
            check(upright.compress(Bitmap.CompressFormat.JPEG, 78, buffer))
            check(buffer.size() in 1..MAX_FRAME)
            return buffer.toByteArray()
        } finally {
            if (upright !== source) upright.recycle()
        }
    } finally {
        source.recycle()
    }
}
