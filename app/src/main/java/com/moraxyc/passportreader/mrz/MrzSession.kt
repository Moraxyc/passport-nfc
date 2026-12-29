package com.moraxyc.passportreader.mrz

internal class MrzSession(
    private val onLocking: (Boolean) -> Unit,
    private val onResult: (MrzAccessKey) -> Unit,
) {
    sealed interface Source
    class Live : Source {
        val consensus = MrzConsensus()
    }
    class Photo : Source

    // The worker captures the source. Only the main thread commits its result.
    @Volatile private var source: Source? = Live()
    val live get() = source as? Live

    fun resetOrientation() {
        if (live != null) resumeLive()
    }

    fun resumeLive() {
        if (source == null) return
        source = Live()
        onLocking(false)
    }

    fun beginPhoto(): Photo? {
        if (source == null) return null
        val photo = Photo()
        source = photo
        onLocking(false)
        return photo
    }

    fun frame(input: Live, key: MrzAccessKey?, nowMs: Long) {
        if (source !== input) return
        val confirmed = key?.let { input.consensus.record(it, nowMs) }
        if (confirmed != null) finish(confirmed) else onLocking(input.consensus.hasPending(nowMs))
    }

    fun acceptPhoto(input: Photo, key: MrzAccessKey?): PhotoOutcome {
        if (source !== input) return PhotoOutcome.DISCARDED
        if (key == null) return PhotoOutcome.MISS
        finish(key)
        return PhotoOutcome.CONFIRMED
    }

    enum class PhotoOutcome { DISCARDED, MISS, CONFIRMED }

    private fun finish(key: MrzAccessKey) {
        source = null
        onResult(key)
    }

    fun close() {
        source = null
    }
}
