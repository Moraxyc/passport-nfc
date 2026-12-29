package com.moraxyc.passportreader.mrz

internal sealed interface OcrModelState {
    data object Ready : OcrModelState
    data class Downloading(val percent: Int?) : OcrModelState
    data object Unavailable : OcrModelState
}
