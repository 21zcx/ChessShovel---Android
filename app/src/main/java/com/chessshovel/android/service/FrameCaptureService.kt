package com.chessshovel.android.service

import android.content.Context
import android.graphics.*
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.view.WindowManager
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class FrameCaptureService(
    private val projection: MediaProjection,
    private val context: Context,
) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val metrics = wm.currentWindowMetrics.bounds
    private val screenW = metrics.width()
    private val screenH = metrics.height()
    private val density = context.resources.displayMetrics.densityDpi

    private val handlerThread = HandlerThread("ChessShovelCapture").also { it.start() }
    private val handler = Handler(handlerThread.looper)

    private val imageReader = ImageReader.newInstance(
        screenW, screenH,
        android.graphics.PixelFormat.RGBA_8888, 2
    )

    private var virtualDisplay: VirtualDisplay? = null

    init {
        virtualDisplay = projection.createVirtualDisplay(
            "ChessShovelCapture",
            screenW, screenH, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader.surface, null, handler
        )
    }

    suspend fun captureFrame(): Bitmap? = suspendCancellableCoroutine { cont ->
        imageReader.setOnImageAvailableListener({ reader ->
            reader.setOnImageAvailableListener(null, null)
            val image: Image? = reader.acquireLatestImage()
            val bmp = image?.let { imageToBitmap(it) }
            image?.close()
            cont.resume(bmp)
        }, handler)
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * screenW
        val bmp = Bitmap.createBitmap(
            screenW + rowPadding / pixelStride,
            screenH, Bitmap.Config.ARGB_8888
        )
        bmp.copyPixelsFromBuffer(plane.buffer)
        return if (rowPadding == 0) bmp
        else Bitmap.createBitmap(bmp, 0, 0, screenW, screenH)
    }

    fun stop() {
        virtualDisplay?.release()
        imageReader.close()
        handlerThread.quit()
    }
}
