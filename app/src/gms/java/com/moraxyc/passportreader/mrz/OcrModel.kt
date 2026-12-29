package com.moraxyc.passportreader.mrz

import android.content.Context
import android.util.Log
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState.STATE_CANCELED
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState.STATE_COMPLETED
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState.STATE_FAILED
import com.google.mlkit.vision.text.TextRecognizer

internal object OcrModel {
    private const val TAG = "OcrModel"

    fun ensure(context: Context, recognizer: TextRecognizer, onState: (OcrModelState) -> Unit) {
        val client = ModuleInstall.getClient(context)
        val listener = object : InstallStatusListener {
            override fun onInstallStatusUpdated(update: ModuleInstallStatusUpdate) {
                when (update.installState) {
                    STATE_COMPLETED -> {
                        client.unregisterListener(this)
                        onState(OcrModelState.Ready)
                    }
                    STATE_FAILED, STATE_CANCELED -> {
                        Log.w(TAG, "OCR module install ended with state ${update.installState}, error ${update.errorCode}")
                        client.unregisterListener(this)
                        onState(OcrModelState.Unavailable)
                    }
                    else -> onState(OcrModelState.Downloading(update.progressInfo?.let { progress ->
                        if (progress.totalBytesToDownload > 0) {
                            (progress.bytesDownloaded * 100 / progress.totalBytesToDownload).toInt()
                        } else {
                            null
                        }
                    }))
                }
            }
        }
        val request = ModuleInstallRequest.newBuilder()
            .addApi(recognizer)
            .setListener(listener)
            .build()
        client.installModules(request)
            .addOnSuccessListener { response ->
                if (response.areModulesAlreadyInstalled()) {
                    client.unregisterListener(listener)
                    onState(OcrModelState.Ready)
                }
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "OCR module install request failed", e)
                client.unregisterListener(listener)
                onState(OcrModelState.Unavailable)
            }
    }
}
