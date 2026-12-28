package com.moraxyc.passportreader

import android.view.View
import android.view.ViewGroup
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar

internal fun AppCompatActivity.showScreen(
    root: View,
    appBar: AppBarLayout,
    toolbar: MaterialToolbar,
    vararg bottomInsetTargets: View,
) {
    enableEdgeToEdge()
    setContentView(root)
    setSupportActionBar(toolbar)

    val initialRootLeft = root.paddingLeft
    val initialRootRight = root.paddingRight
    val initialAppBarTop = appBar.paddingTop
    val initialBottomPaddings = bottomInsetTargets.map { target ->
        if (target is ViewGroup) {
            target.clipToPadding = false
        }
        target.paddingBottom
    }

    ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
        val safe = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
        )
        val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
        val bottom = maxOf(safe.bottom, ime.bottom)

        view.updatePadding(
            left = initialRootLeft + safe.left,
            right = initialRootRight + safe.right,
        )
        appBar.updatePadding(top = initialAppBarTop + safe.top)
        bottomInsetTargets.forEachIndexed { index, target ->
            target.updatePadding(bottom = initialBottomPaddings[index] + bottom)
        }
        insets
    }
    ViewCompat.requestApplyInsets(root)
}
