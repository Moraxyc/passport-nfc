package com.moraxyc.passportreader

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.moraxyc.passportreader.databinding.ChipImageBinding
import com.moraxyc.passportreader.databinding.DialogImagePreviewBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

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
            arguments = bundleOf(ARG_IMAGE_INDEX to imageIndex, ARG_TITLE to title)
        }
    }
}

private fun ChipImage.labelRes(passport: PassportData): Int = when (group) {
    2, 5 -> R.string.portrait
    7 -> R.string.signature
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

private val PROTOCOL_OID_NAMES = mapOf(
    "2.23.136.1.1.5" to "Active Authentication",
    "0.4.0.127.0.7.2.2.1.1" to "Chip Authentication Public Key DH",
    "0.4.0.127.0.7.2.2.1.2" to "Chip Authentication Public Key ECDH",
    "0.4.0.127.0.7.2.2.2" to "Terminal Authentication",
    "0.4.0.127.0.7.2.2.2.1" to "Terminal Authentication RSA",
    "0.4.0.127.0.7.2.2.2.1.1" to "Terminal Authentication RSA SHA-1",
    "0.4.0.127.0.7.2.2.2.1.2" to "Terminal Authentication RSA SHA-256",
    "0.4.0.127.0.7.2.2.2.1.3" to "Terminal Authentication RSA-PSS SHA-1",
    "0.4.0.127.0.7.2.2.2.1.4" to "Terminal Authentication RSA-PSS SHA-256",
    "0.4.0.127.0.7.2.2.2.1.5" to "Terminal Authentication RSA SHA-512",
    "0.4.0.127.0.7.2.2.2.1.6" to "Terminal Authentication RSA-PSS SHA-512",
    "0.4.0.127.0.7.2.2.2.2" to "Terminal Authentication ECDSA",
    "0.4.0.127.0.7.2.2.2.2.1" to "Terminal Authentication ECDSA SHA-1",
    "0.4.0.127.0.7.2.2.2.2.2" to "Terminal Authentication ECDSA SHA-224",
    "0.4.0.127.0.7.2.2.2.2.3" to "Terminal Authentication ECDSA SHA-256",
    "0.4.0.127.0.7.2.2.2.2.4" to "Terminal Authentication ECDSA SHA-384",
    "0.4.0.127.0.7.2.2.2.2.5" to "Terminal Authentication ECDSA SHA-512",
    "0.4.0.127.0.7.2.2.3.1.1" to "Chip Authentication DH 3DES-CBC-CBC",
    "0.4.0.127.0.7.2.2.3.1.2" to "Chip Authentication DH AES-128",
    "0.4.0.127.0.7.2.2.3.1.3" to "Chip Authentication DH AES-192",
    "0.4.0.127.0.7.2.2.3.1.4" to "Chip Authentication DH AES-256",
    "0.4.0.127.0.7.2.2.3.2.1" to "Chip Authentication ECDH 3DES-CBC-CBC",
    "0.4.0.127.0.7.2.2.3.2.2" to "Chip Authentication ECDH AES-128",
    "0.4.0.127.0.7.2.2.3.2.3" to "Chip Authentication ECDH AES-192",
    "0.4.0.127.0.7.2.2.3.2.4" to "Chip Authentication ECDH AES-256",
    "0.4.0.127.0.7.2.2.4.1" to "PACE DH-GM",
    "0.4.0.127.0.7.2.2.4.1.1" to "PACE DH-GM 3DES-CBC-CBC",
    "0.4.0.127.0.7.2.2.4.1.2" to "PACE DH-GM AES-128",
    "0.4.0.127.0.7.2.2.4.1.3" to "PACE DH-GM AES-192",
    "0.4.0.127.0.7.2.2.4.1.4" to "PACE DH-GM AES-256",
    "0.4.0.127.0.7.2.2.4.2" to "PACE ECDH-GM",
    "0.4.0.127.0.7.2.2.4.2.1" to "PACE ECDH-GM 3DES-CBC-CBC",
    "0.4.0.127.0.7.2.2.4.2.2" to "PACE ECDH-GM AES-128",
    "0.4.0.127.0.7.2.2.4.2.3" to "PACE ECDH-GM AES-192",
    "0.4.0.127.0.7.2.2.4.2.4" to "PACE ECDH-GM AES-256",
    "0.4.0.127.0.7.2.2.4.3" to "PACE DH-IM",
    "0.4.0.127.0.7.2.2.4.3.1" to "PACE DH-IM 3DES-CBC-CBC",
    "0.4.0.127.0.7.2.2.4.3.2" to "PACE DH-IM AES-128",
    "0.4.0.127.0.7.2.2.4.3.3" to "PACE DH-IM AES-192",
    "0.4.0.127.0.7.2.2.4.3.4" to "PACE DH-IM AES-256",
    "0.4.0.127.0.7.2.2.4.4" to "PACE ECDH-IM",
    "0.4.0.127.0.7.2.2.4.4.1" to "PACE ECDH-IM 3DES-CBC-CBC",
    "0.4.0.127.0.7.2.2.4.4.2" to "PACE ECDH-IM AES-128",
    "0.4.0.127.0.7.2.2.4.4.3" to "PACE ECDH-IM AES-192",
    "0.4.0.127.0.7.2.2.4.4.4" to "PACE ECDH-IM AES-256",
    "0.4.0.127.0.7.2.2.4.6" to "PACE ECDH-CAM",
    "0.4.0.127.0.7.2.2.4.6.2" to "PACE ECDH-CAM AES-128",
    "0.4.0.127.0.7.2.2.4.6.3" to "PACE ECDH-CAM AES-192",
    "0.4.0.127.0.7.2.2.4.6.4" to "PACE ECDH-CAM AES-256",
    "0.4.0.127.0.7.2.2.5.1.1" to "Restricted Identification DH SHA-1",
    "0.4.0.127.0.7.2.2.5.1.2" to "Restricted Identification DH SHA-256",
    "0.4.0.127.0.7.2.2.5.2.1" to "Restricted Identification ECDH SHA-1",
    "0.4.0.127.0.7.2.2.5.2.2" to "Restricted Identification ECDH SHA-256",
)

private val PROTOCOL_SYMBOLIC_NAMES = mapOf(
    "id-AA" to "Active Authentication",
    "id-PK-DH" to "Chip Authentication Public Key DH",
    "id-PK-ECDH" to "Chip Authentication Public Key ECDH",
    "id-TA" to "Terminal Authentication",
    "id-TA-RSA-v1-5-SHA-1" to "Terminal Authentication RSA SHA-1",
    "id-TA-RSA-v1-5-SHA-256" to "Terminal Authentication RSA SHA-256",
    "id-TA-RSA-PSS-SHA-1" to "Terminal Authentication RSA-PSS SHA-1",
    "id-TA-RSA-PSS-SHA-256" to "Terminal Authentication RSA-PSS SHA-256",
    "id-TA-RSA-v1-5-SHA-512" to "Terminal Authentication RSA SHA-512",
    "id-TA-RSA-PSS-SHA-512" to "Terminal Authentication RSA-PSS SHA-512",
    "id-TA-ECDSA-SHA-1" to "Terminal Authentication ECDSA SHA-1",
    "id-TA-ECDSA-SHA-224" to "Terminal Authentication ECDSA SHA-224",
    "id-TA-ECDSA-SHA-256" to "Terminal Authentication ECDSA SHA-256",
    "id-TA-ECDSA-SHA-384" to "Terminal Authentication ECDSA SHA-384",
    "id-TA-ECDSA-SHA-512" to "Terminal Authentication ECDSA SHA-512",
    "id-CA-DH-3DES-CBC-CBC" to "Chip Authentication DH 3DES-CBC-CBC",
    "id-CA-DH-AES-CBC-CMAC-128" to "Chip Authentication DH AES-128",
    "id-CA-DH-AES-CBC-CMAC-192" to "Chip Authentication DH AES-192",
    "id-CA-DH-AES-CBC-CMAC-256" to "Chip Authentication DH AES-256",
    "id-CA-ECDH-3DES-CBC-CBC" to "Chip Authentication ECDH 3DES-CBC-CBC",
    "id-CA-ECDH-AES-CBC-CMAC-128" to "Chip Authentication ECDH AES-128",
    "id-CA-ECDH-AES-CBC-CMAC-192" to "Chip Authentication ECDH AES-192",
    "id-CA-ECDH-AES-CBC-CMAC-256" to "Chip Authentication ECDH AES-256",
    "id-PACE-DH-GM" to "PACE DH-GM",
    "id-PACE-DH-GM-3DES-CBC-CBC" to "PACE DH-GM 3DES-CBC-CBC",
    "id-PACE-DH-GM-AES-CBC-CMAC-128" to "PACE DH-GM AES-128",
    "id-PACE-DH-GM-AES-CBC-CMAC-192" to "PACE DH-GM AES-192",
    "id-PACE-DH-GM-AES-CBC-CMAC-256" to "PACE DH-GM AES-256",
    "id-PACE-ECDH-GM" to "PACE ECDH-GM",
    "id-PACE-ECDH-GM-3DES-CBC-CBC" to "PACE ECDH-GM 3DES-CBC-CBC",
    "id-PACE-ECDH-GM-AES-CBC-CMAC-128" to "PACE ECDH-GM AES-128",
    "id-PACE-ECDH-GM-AES-CBC-CMAC-192" to "PACE ECDH-GM AES-192",
    "id-PACE-ECDH-GM-AES-CBC-CMAC-256" to "PACE ECDH-GM AES-256",
    "id-PACE-DH-IM" to "PACE DH-IM",
    "id-PACE-DH-IM-3DES-CBC-CBC" to "PACE DH-IM 3DES-CBC-CBC",
    "id-PACE-DH-IM-AES-CBC-CMAC-128" to "PACE DH-IM AES-128",
    "id-PACE-DH-IM-AES-CBC-CMAC-192" to "PACE DH-IM AES-192",
    "id-PACE-DH-IM-AES-CBC-CMAC-256" to "PACE DH-IM AES-256",
    "id-PACE-ECDH-IM" to "PACE ECDH-IM",
    "id-PACE-ECDH-IM-3DES-CBC-CBC" to "PACE ECDH-IM 3DES-CBC-CBC",
    "id-PACE-ECDH-IM-AES-CBC-CMAC-128" to "PACE ECDH-IM AES-128",
    "id-PACE-ECDH-IM-AES-CBC-CMAC-192" to "PACE ECDH-IM AES-192",
    "id-PACE-ECDH-IM-AES-CBC-CMAC-256" to "PACE ECDH-IM AES-256",
    "id-PACE-ECDH-CAM" to "PACE ECDH-CAM",
    "id-PACE-ECDH-CAM-AES-CBC-CMAC-128" to "PACE ECDH-CAM AES-128",
    "id-PACE-ECDH-CAM-AES-CBC-CMAC-192" to "PACE ECDH-CAM AES-192",
    "id-PACE-ECDH-CAM-AES-CBC-CMAC-256" to "PACE ECDH-CAM AES-256",
)

internal fun formatSecurityProtocol(oid: String): String {
    PROTOCOL_OID_NAMES[oid]?.let { return "$it ($oid)" }
    PROTOCOL_SYMBOLIC_NAMES[oid]?.let { return it }
    val family = when {
        oid == "0.4.0.127.0.7.2.2.1" || oid.startsWith("0.4.0.127.0.7.2.2.1.") -> "Chip Authentication Public Key"
        oid.startsWith("0.4.0.127.0.7.2.2.2.") -> "Terminal Authentication"
        oid == "0.4.0.127.0.7.2.2.3" || oid.startsWith("0.4.0.127.0.7.2.2.3.") -> "Chip Authentication"
        oid == "0.4.0.127.0.7.2.2.4" || oid.startsWith("0.4.0.127.0.7.2.2.4.") -> "PACE"
        oid == "0.4.0.127.0.7.2.2.5" || oid.startsWith("0.4.0.127.0.7.2.2.5.") -> "Restricted Identification"
        else -> null
    }
    return if (family != null) "$family ($oid)" else oid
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
        field(R.string.protocols, it.map(::formatSecurityProtocol).distinct().joinToString("\n"))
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
    val copyMrz = View.OnLongClickListener { view ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.mrz), mrzText))
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(context, R.string.chip_copied, Toast.LENGTH_SHORT).show()
        }
        true
    }
    val bodySmall = TypedValue().also {
        context.theme.resolveAttribute(com.google.android.material.R.attr.textAppearanceBodySmall, it, true)
    }
    val lines = TextView(context).apply {
        if (bodySmall.resourceId != 0) TextViewCompat.setTextAppearance(this, bodySmall.resourceId)
        typeface = Typeface.MONOSPACE
        text = mrzText
        setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
        setOnLongClickListener(copyMrz)
    }
    val scroll = HorizontalScrollView(context).apply {
        scrollBarStyle = HorizontalScrollView.SCROLLBARS_INSIDE_INSET
        addView(lines)
        setOnLongClickListener(copyMrz)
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
        setOnLongClickListener(copyMrz)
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
