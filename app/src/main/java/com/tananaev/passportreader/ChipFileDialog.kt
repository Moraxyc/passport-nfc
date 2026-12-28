package com.tananaev.passportreader

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ListView
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale

internal fun showChipFile(context: Context, title: String, bytes: ByteArray) {
    val dialog = MaterialAlertDialogBuilder(context)
    val list = ListView(dialog.context).apply {
        divider = null
        adapter = HexRows(bytes)
        isFastScrollEnabled = true
    }
    dialog.setTitle(title).setView(list).setPositiveButton(android.R.string.ok, null).show()
}

// Format only visible rows: a portrait can contain tens of thousands of bytes.
private class HexRows(private val bytes: ByteArray) : BaseAdapter() {
    private val bytesPerRow = 8
    override fun getCount() = (bytes.size + bytesPerRow - 1) / bytesPerRow
    override fun getItemId(position: Int) = position.toLong() * bytesPerRow
    override fun isEnabled(position: Int) = false
    override fun areAllItemsEnabled() = false

    override fun getItem(position: Int): String {
        val start = position * bytesPerRow
        return buildString {
            append("%04X  ".format(Locale.ROOT, start))
            for (offset in start until minOf(start + bytesPerRow, bytes.size)) {
                if (offset > start) append(' ')
                append("%02X".format(Locale.ROOT, bytes[offset]))
            }
        }
    }

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView ?: LayoutInflater.from(parent.context).inflate(R.layout.hex_row, parent, false)
        (row as TextView).text = getItem(position)
        return row
    }
}
