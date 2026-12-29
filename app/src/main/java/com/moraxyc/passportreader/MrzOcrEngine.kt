package com.moraxyc.passportreader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.moraxyc.passportreader.mrz.MrzAccessKey
import com.moraxyc.passportreader.mrz.MrzParser
import com.moraxyc.passportreader.mrz.MrzTextFragment
import kotlin.math.max
import java.io.Closeable
import java.util.concurrent.Executor

internal class MrzOcrEngine : Closeable {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    fun ensureModel(context: Context, onState: (OcrModelState) -> Unit) =
        OcrModel.ensure(context, recognizer, onState)

    @OptIn(ExperimentalGetImage::class)
    fun recognizeImageProxy(
        imageProxy: ImageProxy,
        callbackExecutor: Executor,
        onResult: (key: MrzAccessKey?, elapsedMs: Long) -> Unit,
    ) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            onResult(null, 0L)
            return
        }
        val startedNs = System.nanoTime()
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        recognizer.process(inputImage)
            .addOnSuccessListener(callbackExecutor) { visionText ->
                val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
                val key = extractMrzFromVisionText(visionText)
                onResult(key, elapsedMs)
            }
            .addOnFailureListener(callbackExecutor) { e ->
                val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
                Log.w(TAG, "ML Kit recognition failed", e)
                onResult(null, elapsedMs)
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    fun recognizeCropBitmap(bitmap: Bitmap): MrzAccessKey? =
        recognizeBitmapBlocking(bitmap, rotationDegrees = 0)

    fun recognizeFullPhoto(bitmap: Bitmap): MrzAccessKey? {
        for (degrees in intArrayOf(0, 90, 270, 180)) {
            recognizeBitmapBlocking(bitmap, degrees)?.let { return it }
        }
        return null
    }

    private fun recognizeBitmapBlocking(bitmap: Bitmap, rotationDegrees: Int): MrzAccessKey? = try {
        val input = InputImage.fromBitmap(bitmap, rotationDegrees)
        val visionText = Tasks.await(recognizer.process(input))
        extractMrzFromVisionText(visionText)
    } catch (e: Exception) {
        Log.w(TAG, "Bitmap recognition failed", e)
        null
    }

    private fun extractMrzFromVisionText(visionText: Text): MrzAccessKey? {
        val fragments = mutableListOf<MrzTextFragment>()
        val rawLines = StringBuilder()
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                rawLines.appendLine(line.text)
                val box = line.boundingBox
                if (box != null) {
                    fragments.add(MrzTextFragment(line.text, box.left, box.top, box.bottom))
                }
            }
        }
        val assembled = MrzParser.assembleLines(fragments)
        return MrzParser.parseTd3(assembled) ?: MrzParser.parseTd3(rawLines.toString())
    }

    override fun close() {
        recognizer.close()
    }

    companion object {
        private const val TAG = "MrzOcrEngine"

        fun decodeGalleryBitmap(context: Context, uri: Uri, maxEdge: Int = 2048): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val stream = context.contentResolver.openInputStream(uri) ?: return null
            stream.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            while (longest / sampleSize > maxEdge) {
                sampleSize *= 2
            }

            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return null

            val exifRotation = readExifRotation(context, uri)
            if (exifRotation == 0) return decoded
            val rotated = rotateBitmap(decoded, exifRotation)
            if (rotated !== decoded) decoded.recycle()
            return rotated
        }

        private fun readExifRotation(context: Context, uri: Uri): Int = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                when (
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        } catch (_: Exception) {
            0
        }

        fun rotateBitmap(source: Bitmap, degrees: Int): Bitmap {
            val norm = ((degrees % 360) + 360) % 360
            if (norm == 0) return source
            val matrix = Matrix().apply { postRotate(norm.toFloat()) }
            return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        }
    }
}
