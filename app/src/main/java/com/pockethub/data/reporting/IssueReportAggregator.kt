package com.pockethub.data.reporting

/**
 * One *problem* as a developer thinks of it: N raw [IssueEvent]s collapsed by
 * [IssueEvent.fingerprint] into a single entry with an occurrence count,
 * time window, versions and devices affected, and a representative sample.
 *
 * Raw event list is kept (capped) so the UI can still show "the last 3 times".
 */
data class IssueGroup(
    val kind: IssueKind,
    val signature: String,
    val fingerprint: String,
    val title: String,
    val count: Int,
    val firstTs: Long,
    val lastTs: Long,
    val versions: List<String>,
    val devices: List<String>,
    val sample: IssueEvent,
    val occurrences: List<IssueEvent>,
    /** Whether the latest occurrence has a different stack from the sample. */
    val stackVaries: Boolean,
) {
    val firstIso: String get() = sample.isoTs
    val lastIso: String
        get() = occurrences.lastOrNull { it.ts == lastTs }?.isoTs ?: sample.isoTs
}

/**
 * Collapse a raw event list into [IssueGroup]s, newest first by lastTs.
 *
 * Grouping key = fingerprint (signature + normalized full stack). Two runs of
 * the same crash on the same code stack become ONE group with count=N instead
 * of N entries flooding the digest.
 */
object IssueReportAggregator {

    fun group(events: List<IssueEvent>): List<IssueGroup> {
        if (events.isEmpty()) return emptyList()
        val byKey = LinkedHashMap<String, MutableList<IssueEvent>>()
        for (e in events) {
            val key = e.fingerprint.ifBlank { e.signature }
            byKey.getOrPut(key) { mutableListOf() }.add(e)
        }
        return byKey.values
            .map { list -> toGroup(list) }
            .sortedByDescending { it.lastTs }
    }

    private fun toGroup(events: List<IssueEvent>): IssueGroup {
        val sorted = events.sortedBy { it.ts }
        val first = sorted.first()
        val last = sorted.last()
        val sample = pickSample(sorted)
        val versions = sorted.map { it.appVersionName }.filter { it.isNotBlank() }.distinct()
        val devices = sorted.map { it.deviceModel }.filter { it.isNotBlank() }.distinct()
        val stacks = sorted.map { it.stackTrace }.distinct()
        val cap = sorted.takeLast(MAX_OCCURRENCES_PER_GROUP)
        return IssueGroup(
            kind = first.kind,
            signature = first.signature.ifBlank { first.fingerprint },
            fingerprint = first.fingerprint.ifBlank { first.signature },
            title = titleOf(first),
            count = sorted.size,
            firstTs = first.ts,
            lastTs = last.ts,
            versions = versions,
            devices = devices,
            sample = sample,
            occurrences = cap,
            stackVaries = stacks.size > 1,
        )
    }

    /** Representative = the most complete stack (longest) among occurrences. */
    private fun pickSample(sorted: List<IssueEvent>): IssueEvent =
        sorted.maxByOrNull { it.stackTrace.length } ?: sorted.first()

    /** Short human title: first non-noise line of the subject. */
    fun titleOf(e: IssueEvent): String {
        val subject = e.subject.lineSequence().firstOrNull()?.trim().orEmpty()
        return subject.ifBlank { "${e.kind.id} event" }
    }

    private const val MAX_OCCURRENCES_PER_GROUP = 5
}
