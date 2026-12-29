package com.moraxyc.passportreader.result

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.moraxyc.passportreader.R
import com.moraxyc.passportreader.chip.ChipImage
import com.moraxyc.passportreader.chip.PassportData
import com.moraxyc.passportreader.chip.isRestricted
import com.moraxyc.passportreader.databinding.ChipImageBinding
import com.moraxyc.passportreader.databinding.DialogImagePreviewBinding
import com.moraxyc.passportreader.scan.ScanState
import com.moraxyc.passportreader.scan.ScanViewModel
import com.moraxyc.passportreader.trust.Authentication
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun ChipImage.showPreview(activity: AppCompatActivity) {
    val fm = activity.supportFragmentManager
    if (fm.isStateSaved || fm.findFragmentByTag(ImagePreviewDialogFragment.TAG) != null) return
    val passport = (ViewModelProvider(activity)[ScanViewModel::class.java].state.value as? ScanState.Complete)?.passport
        ?: return
    if (passport.images.isEmpty()) return
    val index = passport.images.indexOfFirst { it === this }.takeIf { it >= 0 } ?: 0
    val baseTitle = activity.getString(R.string.file_title, group, activity.getString(labelRes(passport)))
    val title = dimensions?.let { "$baseTitle · $it" } ?: baseTitle
    ImagePreviewDialogFragment.newInstance(index, title).show(fm, ImagePreviewDialogFragment.TAG)
}

class ImagePreviewDialogFragment : DialogFragment() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (resolveImage() == null) {
            showsDialog = false
            dismissAllowingStateLoss()
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val image = resolveImage()
        if (image == null) {
            dismissAllowingStateLoss()
            return MaterialAlertDialogBuilder(requireContext()).create()
        }
        val title = requireArguments().getString(ARG_TITLE)?.takeIf { it.isNotBlank() }
            ?: getString(R.string.image)
        val builder = MaterialAlertDialogBuilder(requireContext())
        val binding = DialogImagePreviewBinding.inflate(LayoutInflater.from(builder.context))
        binding.preview.contentDescription = title
        val dialog = builder
            .setTitle(title)
            .setView(binding.root)
            .setPositiveButton(android.R.string.ok, null)
            .create()
        lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.Default) { image.decode(1200) }
            if (!isAdded) return@launch
            if (bitmap != null) {
                binding.progress.isVisible = false
                binding.preview.setImageBitmap(bitmap)
                binding.preview.isVisible = true
                binding.preview.animate().alpha(1f).setDuration(150L).start()
            } else {
                Toast.makeText(requireContext(), R.string.image_error, Toast.LENGTH_SHORT).show()
                dismissAllowingStateLoss()
            }
        }
        return dialog
    }

    private fun resolveImage(): ChipImage? {
        val index = arguments?.getInt(ARG_IMAGE_INDEX, -1) ?: return null
        val state = ViewModelProvider(requireActivity())[ScanViewModel::class.java].state.value as? ScanState.Complete
            ?: return null
        return state.passport.images.getOrNull(index)
    }

    companion object {
        const val TAG = "ImagePreviewDialog"
        private const val ARG_IMAGE_INDEX = "imageIndex"
        private const val ARG_TITLE = "title"

        internal fun newInstance(imageIndex: Int, title: String) = ImagePreviewDialogFragment().apply {
            arguments = Bundle().apply {
                putInt(ARG_IMAGE_INDEX, imageIndex)
                putString(ARG_TITLE, title)
            }
        }
    }
}

private fun ChipImage.labelRes(passport: PassportData): Int = when (group) {
    2, 5 -> R.string.portrait
    7 -> R.string.handwritten_signature
    11 -> R.string.citizenship
    12 -> if (data === passport.document?.imageOfFront) R.string.image_front else R.string.image_rear
    else -> R.string.image
}

private fun View.dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

private fun LinearLayout.byteCount(size: Int) = resources.getQuantityString(R.plurals.bytes, size, size)

private fun roundedRipple(context: Context, radiusPx: Float): Drawable {
    val tv = TypedValue()
    context.theme.resolveAttribute(androidx.appcompat.R.attr.colorControlHighlight, tv, true)
    val color = if (tv.resourceId != 0) {
        ContextCompat.getColorStateList(context, tv.resourceId)
    } else {
        ColorStateList.valueOf(tv.data)
    } ?: ColorStateList.valueOf(0x1F000000)
    val mask = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
        setColor(Color.WHITE)
    }
    return RippleDrawable(color, null, mask)
}

internal fun LinearLayout.showFiles(activity: AppCompatActivity, passport: PassportData) {
    val files = passport.files
    val mrz = passport.mrz
    row(R.string.access, files.accessProtocol ?: context.getString(R.string.unknown))
    row("LDS", files.directory?.ldsVersion ?: files.sod?.ldsVersion)
    row("Unicode", files.directory?.unicodeVersion ?: files.sod?.unicodeVersion)
    heading(R.string.mrz)
    addMrzCard(mrz.toString().trimEnd())
    if (passport.images.isNotEmpty()) heading(R.string.images)
    for (image in passport.images) {
        val item = ChipImageBinding.inflate(LayoutInflater.from(context), this, true)
        item.title.text = context.getString(R.string.file_title, image.group, context.getString(image.labelRes(passport)))
        item.caption.text = listOfNotNull(image.type, image.dimensions, byteCount(image.data.size)).joinToString("\n")
        activity.lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.Default) { image.decode(240) }
            if (bitmap == null) {
                item.caption.append("\n" + context.getString(R.string.no_preview))
            } else {
                item.thumbnail.setImageBitmap(bitmap)
                val ripple = TypedValue().also {
                    context.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
                }
                if (ripple.resourceId != 0) {
                    item.root.foreground = ContextCompat.getDrawable(context, ripple.resourceId)
                }
                item.root.isFocusable = true
                item.root.setOnClickListener { image.showPreview(activity) }
            }
        }
    }
    passport.protocols?.let {
        field(R.string.protocols, it.map { oid -> formatSecurityProtocol(oid, context::getString) }.distinct().joinToString("\n"))
    }
    passport.activeKey?.let { field(R.string.active_key, it.description()) }
    heading(R.string.files)
    fileRow(activity, "EF.SOD", FILE_KEY_SOD, files.sodBytes)
    for (number in files.advertised) {
        val title = groupTitle(number)
        val data = files.groups[number]
        if (data != null) {
            fileRow(activity, title, "DG$number", data)
        } else {
            val status = if (isRestricted(number)) R.string.restricted else R.string.unread
            row(title, context.getString(status))?.apply {
                root.minimumHeight = dp(48)
                root.setPaddingRelative(dp(8), root.paddingTop, dp(8), root.paddingBottom)
                chevron.visibility = View.INVISIBLE
            }
        }
    }
}

private fun LinearLayout.addMrzCard(mrzText: String) {
    val label = context.getString(R.string.mrz)
    val bodySmall = TypedValue().also {
        context.theme.resolveAttribute(com.google.android.material.R.attr.textAppearanceBodySmall, it, true)
    }
    val lines = TextView(context).apply {
        if (bodySmall.resourceId != 0) TextViewCompat.setTextAppearance(this, bodySmall.resourceId)
        typeface = Typeface.MONOSPACE
        text = mrzText
        setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
        enableLongPressCopy(label, mrzText)
    }
    val scroll = HorizontalScrollView(context).apply {
        scrollBarStyle = HorizontalScrollView.SCROLLBARS_INSIDE_INSET
        addView(lines)
        enableLongPressCopy(label, mrzText)
    }
    val card = MaterialCardView(context, null, com.google.android.material.R.attr.materialCardViewFilledStyle).apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        )
        setCardBackgroundColor(
            MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainerLow),
        )
        radius = dp(12).toFloat()
        strokeWidth = 0
        val pad = dp(12)
        setContentPadding(pad, pad, pad, pad)
        addView(scroll)
        enableLongPressCopy(label, mrzText)
    }
    addView(card)
}

private fun LinearLayout.fileRow(activity: AppCompatActivity, title: String, fileKey: String, bytes: ByteArray) {
    val row = row(title, byteCount(bytes.size)) ?: return
    row.root.minimumHeight = dp(48)
    row.root.setPaddingRelative(dp(8), row.root.paddingTop, dp(8), row.root.paddingBottom)
    row.root.background = roundedRipple(context, dp(8).toFloat())
    row.root.isFocusable = true
    row.value.setTextIsSelectable(false)
    row.chevron.isVisible = true
    row.root.setOnClickListener { showChipFile(activity, title, fileKey) }
}
