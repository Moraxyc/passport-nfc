package com.moraxyc.passportreader.mrz

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.core.content.ContextCompat
import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.Executors

internal class MrzScanner(
    private val context: Context,
    private val session: MrzSession,
) : ImageAnalysis.Analyzer {
    private val main = ContextCompat.getMainExecutor(context)
    private val worker = Executors.newSingleThreadExecutor()
    val executor: Executor get() = worker
    private val engine by lazy { MrzOcrEngine() }
    @Volatile var model: OcrModelState? = null
        private set

    fun start(onState: (OcrModelState) -> Unit) {
        worker.execute {
            engine.ensureModel(context) { state ->
                main.execute {
                    model = state
                    onState(state)
                }
            }
        }
    }

    override fun analyze(image: ImageProxy) {
        try {
            val input = session.live ?: return
            if (model != OcrModelState.Ready) return
            val started = SystemClock.elapsedRealtime()
            val key = engine.recognizeFrame(image)
            val now = SystemClock.elapsedRealtime()
            Log.d("MrzScanner", "Frame ${image.width}x${image.height} ms=${now - started} hit=${key != null}")
            main.execute { session.frame(input, key, now) }
        } finally {
            image.close()
        }
    }

    fun readPhoto(uri: Uri, onMiss: (Bitmap?) -> Unit) {
        val input = session.beginPhoto() ?: return
        worker.execute {
            val bitmap = try {
                decodeGalleryBitmap(context, uri)
            } catch (error: IOException) {
                Log.w("MrzScanner", "Cannot read photo", error)
                null
            } catch (error: SecurityException) {
                Log.w("MrzScanner", "Cannot access photo", error)
                null
            }
            val key = bitmap?.let(engine::recognizeFullPhoto)
            main.execute {
                if (session.acceptPhoto(input, key) == MrzSession.PhotoOutcome.MISS) {
                    onMiss(bitmap)
                } else {
                    bitmap?.recycle()
                }
            }
        }
    }

    fun readCrop(cropped: Bitmap, onMiss: () -> Unit) {
        val input = session.beginPhoto() ?: return cropped.recycle()
        worker.execute {
            val key = try {
                engine.recognizeCropBitmap(cropped)
            } finally {
                cropped.recycle()
            }
            main.execute {
                if (session.acceptPhoto(input, key) == MrzSession.PhotoOutcome.MISS) onMiss()
            }
        }
    }

    fun close() {
        session.close()
        worker.execute { engine.close() }
        worker.shutdown()
    }
}
