/*
 * Copyright 2016 - 2022 Anton Tananaev (anton.tananaev@gmail.com)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.moraxyc.passportreader.chip

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.gemalto.jp2.JP2Decoder
import org.jmrtd.lds.ImageInfo
import org.jnbis.WsqDecoder
import java.io.DataInputStream

internal class ChipImage(
    val group: Int,
    val data: ByteArray,
    mimeType: String? = null,
    width: Int = 0,
    height: Int = 0,
) {
    constructor(group: Int, image: ImageInfo) : this(
        group,
        ByteArray(image.imageLength).also { DataInputStream(image.imageInputStream).readFully(it) },
        image.mimeType,
        image.width,
        image.height,
    )

    private val jp2 = data.size >= 12 && data.copyOfRange(0, 12).contentEquals(JP2_SIGNATURE) ||
        (data.size >= 2 && data[0] == (-1).toByte() && data[1] == 0x4f.toByte())
    private val bounds = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        BitmapFactory.decodeByteArray(data, 0, data.size, this)
    }
    val dimensions = when {
        bounds.outWidth > 0 && bounds.outHeight > 0 -> "${bounds.outWidth} × ${bounds.outHeight}"
        width > 0 && height > 0 -> "$width × $height"
        else -> null
    }
    val type = if (jp2) "image/jp2" else bounds.outMimeType ?: mimeType

    fun decode(maxSide: Int): Bitmap? {
        return try {
            when {
                jp2 -> {
                    val decoder = JP2Decoder(data)
                    val header = decoder.readHeader() ?: return null
                    val side = maxOf(header.width, header.height)
                    if (side !in 1..MAX_SOURCE_SIDE) return null
                    val skip = steps(side, maxSide).coerceAtMost(header.numResolutions - 1)
                    if (skip < 0 || (side shr skip) > maxSide * 2) return null
                    decoder.setSkipResolutions(skip).decode()
                }
                type == "image/x-wsq" -> {
                    val image = WsqDecoder().decode(data.inputStream())
                    val pixels = IntArray(image.pixels.size) { (image.pixels[it].toInt() and 255) * 0x010101 or 0xff000000.toInt() }
                    Bitmap.createBitmap(pixels, image.width, image.height, Bitmap.Config.ARGB_8888)
                }
                else -> {
                    val side = maxOf(bounds.outWidth, bounds.outHeight)
                    if (side !in 1..MAX_SOURCE_SIDE) return null
                    val options = BitmapFactory.Options().apply { inSampleSize = 1 shl steps(side, maxSide) }
                    BitmapFactory.decodeByteArray(data, 0, data.size, options)
                }
            }
        } catch (_: Exception) {
            null
        } catch (_: UnsatisfiedLinkError) {
            null
        }
    }

    private fun steps(side: Int, limit: Int): Int {
        var steps = 0
        while ((side shr (steps + 1)) >= limit) steps++
        return steps
    }

    private companion object {
        val JP2_SIGNATURE = byteArrayOf(0, 0, 0, 12, 106, 80, 32, 32, 13, 10, -121, 10)
        const val MAX_SOURCE_SIDE = 8192
    }
}
