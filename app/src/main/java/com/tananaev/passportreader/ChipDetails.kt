package com.tananaev.passportreader

import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tananaev.passportreader.databinding.ChipImageBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun ChipImage.showPreview(activity: AppCompatActivity) {
    val view = ImageView(activity).apply {
        adjustViewBounds = true
        setBackgroundColor(Color.WHITE)
        contentDescription = activity.getString(R.string.image)
    }
    val dialog = MaterialAlertDialogBuilder(activity).setView(view)
        .setPositiveButton(android.R.string.ok, null).show()
    activity.lifecycleScope.launch {
        val bitmap = withContext(Dispatchers.Default) { decode(1200) }
        if (!dialog.isShowing) return@launch
        if (bitmap != null) view.setImageBitmap(bitmap) else {
            dialog.dismiss()
            Toast.makeText(activity, R.string.image_error, Toast.LENGTH_SHORT).show()
        }
    }
}

private fun LinearLayout.byteCount(size: Int) = resources.getQuantityString(R.plurals.bytes, size, size)

internal fun LinearLayout.showFiles(activity: AppCompatActivity, passport: PassportData) {
    val files = passport.files
    val mrz = passport.mrz
    row(R.string.access, files.accessProtocol ?: context.getString(R.string.unknown))
    row("LDS", files.directory?.ldsVersion ?: files.sod?.ldsVersion)
    row("Unicode", files.directory?.unicodeVersion ?: files.sod?.unicodeVersion)
    heading(R.string.mrz)
    val lines = TextView(context).apply {
        typeface = Typeface.MONOSPACE
        text = mrz.toString().trimEnd()
        setTextIsSelectable(true)
    }
    addView(HorizontalScrollView(context).apply {
        scrollBarStyle = HorizontalScrollView.SCROLLBARS_INSIDE_INSET
        addView(lines)
    })
    if (passport.images.isNotEmpty()) heading(R.string.images)
    for (image in passport.images) {
        val item = ChipImageBinding.inflate(LayoutInflater.from(context), this, true)
        val label = when (image.group) {
            2, 5 -> R.string.portrait
            7 -> R.string.signature
            11 -> R.string.citizenship
            12 -> if (image.data === passport.document?.imageOfFront) R.string.image_front else R.string.image_rear
            else -> R.string.image
        }
        item.title.text = context.getString(R.string.file_title, image.group, context.getString(label))
        item.caption.text = listOfNotNull(image.type, image.dimensions, byteCount(image.data.size)).joinToString("\n")
        activity.lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.Default) { image.decode(240) }
            if (bitmap == null) {
                item.caption.append("\n" + context.getString(R.string.no_preview))
            } else {
                item.thumbnail.setImageBitmap(bitmap)
                item.root.setOnClickListener { image.showPreview(activity) }
            }
        }
    }
    passport.protocols?.let { field(R.string.protocols, it.distinct().joinToString("\n")) }
    passport.activeKey?.let { field(R.string.active_key, it.description()) }
    heading(R.string.files)
    fileRow("EF.SOD", files.sodBytes)
    for (number in files.advertised) {
        val title = groupTitle(number)
        val data = files.groups[number]
        if (data != null) {
            fileRow(title, data)
        } else {
            val status = if (isRestricted(number)) R.string.restricted else R.string.unread
            row(title, context.getString(status))?.chevron?.visibility = View.INVISIBLE
        }
    }
}

private fun LinearLayout.fileRow(title: String, bytes: ByteArray) {
    val row = row(title, byteCount(bytes.size)) ?: return
    val ripple = TypedValue().also { context.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true) }
    row.root.setBackgroundResource(ripple.resourceId)
    row.value.setTextIsSelectable(false)
    row.chevron.isVisible = true
    row.root.setOnClickListener { showChipFile(context, title, bytes) }
}
