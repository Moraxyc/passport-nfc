package com.moraxyc.passportreader.mrz

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.annotation.OptIn
import androidx.annotation.WorkerThread
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.Closeable

internal class MrzOcrEngine : Closeable {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    fun ensureModel(context: Context, onState: (OcrModelState) -> Unit) =
        OcrModel.ensure(context, recognizer, onState)

    @WorkerThread
    @OptIn(ExperimentalGetImage::class)
    fun recognizeFrame(frame: ImageProxy): MrzAccessKey? {
        val image = frame.image ?: return null
        return recognize { InputImage.fromMediaImage(image, frame.imageInfo.rotationDegrees) }
    }

    @WorkerThread
    fun recognizeCropBitmap(bitmap: Bitmap): MrzAccessKey? = recognize { InputImage.fromBitmap(bitmap, 0) }

    @WorkerThread
    fun recognizeFullPhoto(bitmap: Bitmap): MrzAccessKey? {
        for (degrees in intArrayOf(0, 90, 270, 180)) {
            recognize { InputImage.fromBitmap(bitmap, degrees) }?.let { return it }
        }
        return null
    }

    private inline fun recognize(input: () -> InputImage): MrzAccessKey? = try {
        extractMrzFromVisionText(Tasks.await(recognizer.process(input())))
    } catch (error: Exception) {
        Log.w(TAG, "ML Kit recognition failed", error)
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
    }
}
