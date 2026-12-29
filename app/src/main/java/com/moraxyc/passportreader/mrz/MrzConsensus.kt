package com.moraxyc.passportreader.mrz

// Letters whose ICAO 9303 check-digit values collide mod 10 with digits (e.g. Z=35 vs 5, G=16 vs 6).
private val MOD10_DIGIT_COLLIDERS = setOf('Z', 'G', 'Q', 'S', 'I', 'B', 'K', 'U')

private fun hasSuspiciousMod10Letter(documentNumber: String): Boolean {
    var seenDigit = false
    for (c in documentNumber) {
        if (c in '0'..'9') {
            seenDigit = true
        } else if (seenDigit && c in MOD10_DIGIT_COLLIDERS) {
            return true
        }
    }
    return false
}

internal class MrzConsensus {
    private data class Observation(
        val key: MrzAccessKey,
        val timestampMs: Long,
    )

    private val recent = ArrayDeque<Observation>()

    fun record(key: MrzAccessKey, nowMs: Long): MrzAccessKey? {
        prune(nowMs)
        recent.addLast(Observation(key, nowMs))
        while (recent.size > MAX_OBSERVATIONS) {
            recent.removeFirst()
        }

        val matching = recent.count { it.key == key }
        val hasConflict = recent.any { it.key != key }
        val required = if (hasSuspiciousMod10Letter(key.documentNumber) || hasConflict) {
            3
        } else {
            2
        }
        return if (matching >= required) key else null
    }

    fun hasPending(nowMs: Long): Boolean {
        prune(nowMs)
        return recent.isNotEmpty()
    }

    private fun prune(nowMs: Long) {
        while (recent.isNotEmpty() && nowMs - recent.first().timestampMs > WINDOW_MS) {
            recent.removeFirst()
        }
    }

    private companion object {
        const val WINDOW_MS = 2_000L
        const val MAX_OBSERVATIONS = 6
    }
}
