package com.moraxyc.passportreader

import android.content.Context
import com.google.mlkit.vision.text.TextRecognizer

internal object OcrModel {
    fun ensure(context: Context, recognizer: TextRecognizer, onState: (OcrModelState) -> Unit) {
        onState(OcrModelState.Ready)
    }
}
