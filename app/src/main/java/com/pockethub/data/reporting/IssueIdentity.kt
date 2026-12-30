package com.pockethub.data.reporting

import java.security.MessageDigest

/**
 * Stable identity for a severe event.
 *
 * A stack trace is full of run-to-run noise (object hash codes, lambda
 * counters, line numbers in synthetic frames, timestamps). Two crashes that
 * a developer would call "the same bug" must produce the same [signature],
 * otherwise the digest fills with duplicates and the count misleads.
 */
object IssueIdentity {

    private val HASH_RE = Regex("@[0-9a-fA-F]+")
    private val NUMBER_RE = Regex("\\b\\d+\\b")
    private val LAMBDA_RE = Regex("\\$\\d+")
    private val OBJ_ID_RE = Regex("\\$[A-Za-z0-9_]+")
    private val WHITESPACE_RE = Regex("\\s+")

    /**
     * Signature: kind + normalized head of the message + the first meaningful
     * stack frame(s). Deliberately coarse — collapsing near-identical events
     * is the whole point.
     */
    fun signature(kind: IssueKind, subject: String, stackTrace: String): String {
        val normalizedSubject = normalizeText(subject)
        val frames = topFrames(stackTrace, count = 3)
        val raw = buildString {
            append(kind.id)
            append('|')
            append(normalizedSubject)
            append('|')
            append(frames.joinToString("|"))
        }
        return sha1(raw)
    }

    /**
     * Fingerprint: signature + the full normalized stack. Used to decide
     * whether two events with the same signature are the SAME incident
     * (identical stack) or two related but distinct ones (different stack).
     */
    fun fingerprint(kind: IssueKind, signature: String, stackTrace: String): String {
        val normalizedStack = normalizeText(stackTrace)
        return sha1("$signature|$normalizedStack")
    }

    /** Pull the first [count] stack frames, dropping synthetic/compiler noise. */
    internal fun topFrames(stackTrace: String, count: Int): List<String> {
        if (stackTrace.isBlank()) return emptyList()
        val frames = stackTrace.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { !it.startsWith("at ") || (!it.contains("androidx.") || it.contains("com.pockethub")) }
            .filter { !it.startsWith("at java.lang.Thread") }
        return frames.take(count).map { normalizeFrame(it) }
    }

    private fun normalizeFrame(frame: String): String {
        // Strip line numbers so the same crash after a rebuild still groups.
        val withoutLine = frame.replace(Regex(":\\d+\\)?$"), ")")
        return normalizeText(withoutLine)
    }

    private fun normalizeText(text: String): String {
        var out = text
        out = HASH_RE.replace(out, "")
        out = LAMBDA_RE.replace(out, "LAMBDA")
        out = NUMBER_RE.replace(out, "N")
        out = WHITESPACE_RE.replace(out, " ")
        return out.trim()
    }

    private fun sha1(text: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(text.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
