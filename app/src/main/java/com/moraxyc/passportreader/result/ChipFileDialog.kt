package com.moraxyc.passportreader.result

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.moraxyc.passportreader.R
import com.moraxyc.passportreader.chip.ChipFiles
import com.moraxyc.passportreader.databinding.DialogChipFileHeaderBinding
import com.moraxyc.passportreader.scan.ScanState
import com.moraxyc.passportreader.scan.ScanViewModel
import kotlin.math.roundToInt
import java.util.Locale

internal const val FILE_KEY_SOD = "SOD"

internal fun showChipFile(activity: AppCompatActivity, title: String, fileKey: String) {
    val fm = activity.supportFragmentManager
    if (fm.isStateSaved || fm.findFragmentByTag(ChipFileDialogFragment.TAG) != null) return
    ChipFileDialogFragment.newInstance(title, fileKey).show(fm, ChipFileDialogFragment.TAG)
}

internal fun resolveFileBytes(files: ChipFiles, fileKey: String): ByteArray? = when {
    fileKey == FILE_KEY_SOD -> files.sodBytes
    fileKey.startsWith("DG") -> fileKey.removePrefix("DG").toIntOrNull()?.let { files.groups[it] }
    else -> null
}

internal fun formatHexRow(bytes: ByteArray, start: Int, bytesPerRow: Int = 8): String {
    val end = minOf(start + bytesPerRow, bytes.size)
    return buildString {
        append("%04X  ".format(Locale.ROOT, start))
        for (i in 0 until bytesPerRow) {
            if (i > 0) append(' ')
            val index = start + i
            if (index < bytes.size) {
                append("%02X".format(Locale.ROOT, bytes[index].toInt() and 0xFF))
            } else {
                append("  ")
            }
        }
        append("  ")
        for (offset in start until end) {
            val value = bytes[offset].toInt() and 0xFF
            append(if (value in 0x20..0x7E) value.toChar() else '.')
        }
    }
}

class ChipFileDialogFragment : DialogFragment() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (resolveBytes() == null) {
            showsDialog = false
            dismissAllowingStateLoss()
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val bytes = resolveBytes()
        if (bytes == null) {
            dismissAllowingStateLoss()
            return MaterialAlertDialogBuilder(requireContext()).create()
        }
        val title = requireArguments().getString(ARG_TITLE).orEmpty()
        val builder = MaterialAlertDialogBuilder(requireContext())
        val header = DialogChipFileHeaderBinding.inflate(LayoutInflater.from(builder.context))
        header.title.text = title
        header.subtitle.text = resources.getQuantityString(R.plurals.bytes, bytes.size, bytes.size)
        val verticalPadding = (12 * resources.displayMetrics.density).roundToInt()
        val list = ListView(builder.context).apply {
            divider = null
            adapter = HexRows(bytes)
            isFastScrollEnabled = true
            clipToPadding = false
            setPadding(0, verticalPadding, 0, verticalPadding)
        }
        return builder
            .setCustomTitle(header.root)
            .setView(list)
            .setPositiveButton(android.R.string.ok, null)
            .create()
    }

    private fun resolveBytes(): ByteArray? {
        val key = arguments?.getString(ARG_FILE_KEY) ?: return null
        val state = ViewModelProvider(requireActivity())[ScanViewModel::class.java].state.value as? ScanState.Complete
            ?: return null
        return resolveFileBytes(state.passport.files, key)
    }

    companion object {
        const val TAG = "ChipFileDialog"
        private const val ARG_TITLE = "title"
        private const val ARG_FILE_KEY = "fileKey"

        internal fun newInstance(title: String, fileKey: String) = ChipFileDialogFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_TITLE, title)
                putString(ARG_FILE_KEY, fileKey)
            }
        }
    }
}

// Format only visible rows: a portrait can contain tens of thousands of bytes.
private class HexRows(private val bytes: ByteArray) : BaseAdapter() {
    private val bytesPerRow = 8
    override fun getCount() = (bytes.size + bytesPerRow - 1) / bytesPerRow
    override fun getItemId(position: Int) = position.toLong() * bytesPerRow
    override fun isEnabled(position: Int) = false
    override fun areAllItemsEnabled() = false

    override fun getItem(position: Int): String = formatHexRow(bytes, position * bytesPerRow, bytesPerRow)

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView ?: LayoutInflater.from(parent.context).inflate(R.layout.hex_row, parent, false)
        (row as TextView).text = getItem(position)
        return row
    }
}
