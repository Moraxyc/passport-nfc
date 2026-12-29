package com.moraxyc.passportreader.scan

import android.graphics.Bitmap
import android.util.Base64
import androidx.core.graphics.scale
import com.moraxyc.passportreader.chip.ChipImage

internal sealed interface Portrait {
    class Preview(val bitmap: Bitmap) : Portrait
    class Encoded(val base64: String) : Portrait
}

private const val MAX_PORTRAIT_SIDE = 320

internal fun preparePortrait(images: List<ChipImage>, encodePhoto: Boolean): Portrait? {
    val portrait = images.firstOrNull { it.group == 2 || it.group == 5 } ?: return null
    if (encodePhoto) return Portrait.Encoded(Base64.encodeToString(portrait.data, Base64.DEFAULT))
    val bitmap = portrait.decode(MAX_PORTRAIT_SIDE) ?: return null
    val scale = MAX_PORTRAIT_SIDE.toDouble() / maxOf(bitmap.width, bitmap.height)
    val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
    val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
    return Portrait.Preview(bitmap.scale(width, height))
}
