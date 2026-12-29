package com.moraxyc.passportreader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import com.moraxyc.passportreader.chip.ChipFiles
import com.moraxyc.passportreader.chip.PassportData
import com.moraxyc.passportreader.mrz.MrzParser
import com.moraxyc.passportreader.result.formatMrzName
import com.moraxyc.passportreader.scan.Portrait
import com.moraxyc.passportreader.scan.ScanState
import com.moraxyc.passportreader.trust.Authentication
import com.moraxyc.passportreader.trust.CrlResult
import com.moraxyc.passportreader.trust.PassiveAuthentication
import com.moraxyc.passportreader.trust.Revocation
import com.moraxyc.passportreader.trust.TestIssuer
import com.moraxyc.passportreader.trust.Verification
import org.jmrtd.lds.icao.DG1File
import org.jmrtd.lds.icao.MRZInfo

internal class SamplePassport {
    private val names = "P<UTOERIKSSON<<ANNA<MARIA".padEnd(44, '<')
    private val details = "L898902C36UTO7408122F3204153<<<<<<<<<<<<<<04"
    val key = checkNotNull(MrzParser.parseTd3Line2(details))
    private val document = DG1File(MRZInfo(names + details))
    private val portrait = createBitmap(260, 340).also { bitmap ->
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(210, 229, 234))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(92, 134, 149) }
        canvas.drawCircle(130f, 126f, 70f, paint)
        canvas.drawOval(16f, 212f, 244f, 460f, paint)
    }

    fun result(): ScanState.Complete {
        val files = ChipFiles("PACE", Authentication.PASS, mapOf(1 to document.encoded), null, byteArrayOf(), null)
        val passport = PassportData(files, key.dateOfBirth, key.dateOfExpiry)
        val issuer = TestIssuer()
        val verification = Verification(
            issuer.issue(issuer.keys.public), issuer.certificate, true, mapOf(1 to true, 2 to true),
        )
        val authentication = PassiveAuthentication.evaluate(verification) { CrlResult(Revocation.NOT_REVOKED) }
        return ScanState.Complete(passport, authentication, Portrait.Preview(portrait))
    }

    // Only the camera frame is synthetic. Position the two lines using the live overlay's guide.
    fun cameraFrame(width: Int, height: Int, guide: RectF): Bitmap {
        val frame = createBitmap(width, height)
        val canvas = Canvas(frame)
        canvas.drawColor(Color.rgb(56, 71, 84))
        canvas.translate(guide.left, guide.top)
        val scale = guide.width() / 1000f
        canvas.scale(scale, scale)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.rgb(248, 245, 224)
        canvas.drawRoundRect(-30f, -560f, 1030f, 262f, 20f, 20f, paint)
        paint.color = Color.rgb(181, 216, 212)
        canvas.drawRect(-30f, -532f, 1030f, -429f, paint)
        paint.color = Color.rgb(27, 64, 85)
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = 40f
        canvas.drawText("SPECIMEN   /   SAMPLE PASSPORT", 46f, -468f, paint)
        canvas.drawBitmap(portrait, null, RectF(46f, -380f, 306f, -40f), paint)
        paint.typeface = Typeface.DEFAULT
        val mrz = document.mrzInfo
        val fields = listOf(
            "SURNAME" to mrz.primaryIdentifier,
            "GIVEN NAMES" to formatMrzName(mrz.secondaryIdentifier),
            "DOCUMENT NO." to key.documentNumber,
        )
        fields.forEachIndexed { index, (label, value) ->
            val baseline = -345f + 120f * index
            paint.textSize = 23f
            canvas.drawText(label, 368f, baseline, paint)
            paint.textSize = 38f
            canvas.drawText(value, 368f, baseline + 50f, paint)
        }
        paint.typeface = Typeface.MONOSPACE
        paint.textSize = 34f
        paint.textScaleX = 910f / paint.measureText(names)
        val guideHeight = guide.height() / scale
        canvas.drawText(names, 45f, guideHeight * 0.42f, paint)
        canvas.drawText(details, 45f, guideHeight * 0.74f, paint)
        return frame
    }
}
