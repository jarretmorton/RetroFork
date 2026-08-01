package com.swordfish.lemuroid.lib.diagnostics

/**
 * Prepares diagnostic text for the clipboard.
 *
 * The clipboard is not a file: `setPrimaryClip` hands the data to the system clipboard service
 * across a Binder transaction, and a large clip either throws or — on several OEM builds — is
 * quietly dropped. When that happens the previous clip stays put, so pasting looks like it
 * worked while actually reproducing whatever was copied last time. That failure mode cost a
 * round trip during Phase 2: the same stale log arrived twice.
 *
 * So: bound the size, keep the *newest* lines (the interesting end of a log), and let the caller
 * tell the user when something was dropped.
 */
object DiagnosticsClipText {
    /**
     * Well under the practical Binder ceiling. A 400-line tail of ordinary log lines fits; only
     * the pathological cases — pages of libretro variable dumps — get trimmed.
     */
    const val MAX_CLIP_CHARS = 60_000

    data class Result(
        val text: String,
        val trimmed: Boolean,
    )

    fun forClipboard(
        text: String,
        limit: Int = MAX_CLIP_CHARS,
    ): Result {
        if (text.length <= limit) {
            return Result(text, false)
        }

        val tail = text.takeLast(limit)

        // Cutting at a fixed offset usually lands mid-line. Drop that fragment so the clip starts
        // on a real timestamp rather than a stub that reads like corruption.
        val firstBreak = tail.indexOf('\n')
        val kept = if (firstBreak >= 0) tail.substring(firstBreak + 1) else tail

        return Result(kept, true)
    }
}
