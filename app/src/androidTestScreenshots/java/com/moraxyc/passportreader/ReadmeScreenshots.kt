package com.moraxyc.passportreader

import android.app.LocaleConfig
import android.app.LocaleManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.LocaleList
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.TextView
import androidx.core.graphics.createBitmap
import androidx.core.view.doOnLayout
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.moraxyc.passportreader.databinding.ActivityMrzScanBinding
import com.moraxyc.passportreader.result.ResultScreen
import org.junit.Test
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

@SdkSuppress(minSdkVersion = 33)
class ReadmeScreenshots {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test fun capture() {
        check(context.packageName == "com.moraxyc.passportreader.screenshots")
        val sample = SamplePassport()
        val result = sample.result()
        val intent = Intent(context, MainActivity::class.java)
            .putExtra("passportNumber", sample.key.documentNumber)
            .putExtra("dateOfBirth", sample.key.dateOfBirth.toString())
            .putExtra("dateOfExpiry", sample.key.dateOfExpiry.toString())
        val locales = checkNotNull(context.getSystemService(LocaleManager::class.java))
        val supported = checkNotNull(LocaleConfig(context).supportedLocales)
        for (index in 0 until supported.size()) {
            val locale = supported[index]
            val suffix = ".${locale.toLanguageTag()}"
            locales.applicationLocales = LocaleList(locale)
            instrumentation.waitForIdleSync()
            ActivityScenario.launch<MainActivity>(intent).use { scenario ->
                scenario.onActivity { activity ->
                    check(activity.resources.configuration.locales[0] == locale)
                    activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    val title = activity.findViewById<TextView>(R.id.scan_title)
                    check(title.text == activity.getString(R.string.scan_title)) { "Enable NFC before capturing" }
                }
                scenario.save("nfc$suffix.png")
                scenario.onActivity { activity ->
                    activity.findViewById<View>(R.id.main_layout).isVisible = false
                    val host = activity.findViewById<ViewGroup>(R.id.result_host)
                    host.isVisible = true
                    activity.supportActionBar?.apply {
                        setDisplayHomeAsUpEnabled(true)
                        setTitle(R.string.result_title)
                    }
                    ResultScreen(activity, host, result, 0, {}, {})
                }
                scenario.save("result$suffix.png")
                scenario.onActivity { activity ->
                    val scan = ActivityMrzScanBinding.inflate(activity.layoutInflater)
                    activity.setSupportActionBar(null)
                    activity.setContentView(scan.root)
                    scan.torchButton.isVisible = true
                    scan.previewView.isVisible = false
                    val bars = activity.window.systemBars()
                    scan.topBar.updatePadding(top = scan.topBar.paddingTop + bars.top)
                    scan.bottomControls.updatePadding(bottom = scan.bottomControls.paddingBottom + bars.bottom)
                    scan.root.doOnPreDraw {
                        check(scan.topBar.top + scan.scanPageTitle.top >= bars.top) { "Scan title is clipped" }
                        check(scan.bottomControls.bottom - scan.bottomControls.paddingBottom <= it.height - bars.bottom)
                    }
                    scan.mrzOverlay.doOnLayout { overlay ->
                        val frame = sample.cameraFrame(overlay.width, overlay.height, scan.mrzOverlay.getGuideRect())
                        scan.root.background = BitmapDrawable(activity.resources, frame)
                    }
                }
                scenario.save("scan$suffix.png")
            }
        }
    }

    private fun Window.systemBars() = decorView.rootWindowInsets.getInsets(
        WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
    )

    private fun ActivityScenario<MainActivity>.save(fileName: String) {
        val copy = CompletableFuture<Bitmap>()
        onActivity { activity ->
            val window = activity.window
            val decor = window.decorView
            decor.doOnPreDraw {
                val bars = window.systemBars()
                val bounds = Rect(bars.left, bars.top, decor.width - bars.right, decor.height - bars.bottom)
                check(bounds.height() > bounds.width()) { "Hold the phone in portrait orientation" }
                val image = createBitmap(bounds.width(), bounds.height())
                // A pre-draw listener alone can still copy the previous pane's surface buffer.
                decor.viewTreeObserver.registerFrameCommitCallback {
                    PixelCopy.request(window, bounds, image, { status ->
                        if (status == PixelCopy.SUCCESS) copy.complete(image)
                        else copy.completeExceptionally(IllegalStateException("PixelCopy failed: $status"))
                    }, Handler(Looper.getMainLooper()))
                }
            }
            decor.invalidate()
        }
        val bitmap = copy.get(10, TimeUnit.SECONDS)
        File(context.filesDir, fileName).outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        bitmap.recycle()
    }
}
