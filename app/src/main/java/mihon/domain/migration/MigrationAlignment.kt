package mihon.domain.migration

import kotlin.math.abs
import kotlin.math.floor

/**
 * MugiVerse: lines up the chapters of a book's old and new source before a migration, and decides
 * what reading state can safely move across. Pure (no Android, no database) so it can be tested.
 *
 * Only pairs that are reliable carry anything across:
 *  - EXACT   the same chapter number on both sides (duplicates from several groups count as one)
 *  - SPLIT   an old whole chapter N that the new source cut into two or more parts N.1, N.2 … (read → all parts read)
 *  - MERGED  old parts N.1, N.2 … that the new source joins into N (read only if every part was read)
 *  - OFFSET  a constant numbering difference, accepted only where the chapter titles agree
 *  - TITLE   unnumbered chapters whose titles agree, one to one
 * Everything else is listed as unmatched and keeps nothing: no "everything up to the highest read
 * number" shortcut, since another edition can number differently.
 *
 * Positions inside a chapter are never copied for manga (pages differ between editions); the chapter
 * is kept as the Continue Reading point and reopens at its start. Novels store a percentage, which is
 * copied only for an EXACT one-to-one pair whose titles also agree.
 */
object MigrationAlignment {

    data class Ch(
        val id: Long,
        val number: Double,
        val name: String,
        val read: Boolean = false,
        val bookmark: Boolean = false,
        val lastPageRead: Long = 0,
        val dateFetch: Long = 0,
    ) {
        val recognized get() = number >= 0
    }

    enum class Kind { EXACT, SPLIT, MERGED, OFFSET, TITLE }

    data class Match(val old: List<Ch>, val new: List<Ch>, val kind: Kind)

    /** What one new chapter receives. */
    data class Transfer(
        val newId: Long,
        val read: Boolean,
        val bookmark: Boolean,
        /** Novel percentage to keep, or null (start of the chapter). */
        val progress: Long?,
        val dateFetch: Long?,
    )

    data class Result(
        val matches: List<Match>,
        val unmatchedOld: List<Ch>,
        val unmatchedNew: List<Ch>,
        /** The numbering offset found (new = old + offset), if any. */
        val offset: Double?,
        val transfers: List<Transfer>,
        /** Old chapter id → the new chapter its reading history moves to. */
        val historyMap: Map<Long, Long>,
        /** Old chapters in progress whose position could not be copied (Continue opens them at the start). */
        val restartedInProgress: List<Long>,
        /** New chapters where a position inside the chapter means the same place (novels, same number and title). */
        val positionSafe: Set<Long> = emptySet(),
    ) {
        val readUnmatched get() = unmatchedOld.filter { it.read || it.lastPageRead > 0 }
        val split get() = matches.count { it.kind == Kind.SPLIT }
        val merged get() = matches.count { it.kind == Kind.MERGED }
        val renumbered get() = matches.count { it.kind == Kind.OFFSET }
        val readCarried get() = transfers.count { it.read }
        val readBefore get() = matches.flatMap { it.old }.count { it.read } + unmatchedOld.count { it.read }
    }

    private val numberWords = Regex(
        """\b(vol(ume)?|v|ch(apter)?|c|ep(isode)?|part|pt|book|bk|act|chap|no|number)\b\.?\s*[\d.]*""",
        RegexOption.IGNORE_CASE,
    )

    /** The chapter's own title with the numbering removed ("Ch. 12 - The Lantern" → "the lantern"). */
    fun titleKey(name: String): String = name
        .replace(numberWords, " ")
        .lowercase()
        .replace(Regex("""[\d]+(\.\d+)?"""), " ")
        .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
        .trim()
        .split(' ')
        .filter { it.isNotBlank() }
        .joinToString(" ")

    private fun same(a: Double, b: Double) = abs(a - b) < 1e-6

    fun align(old: List<Ch>, new: List<Ch>, novel: Boolean = false): Result {
        val usedOld = HashSet<Long>()
        val usedNew = HashSet<Long>()
        val matches = mutableListOf<Match>()

        // 1. exact numbers (unless the titles show the numbering moved: the old chapter's title sits
        //    on a different new chapter)
        val newByNumber = new.filter { it.recognized }.groupBy { it.number }
        val newTitles = new.map { titleKey(it.name) }.filter { it.isNotEmpty() }.toSet()
        old.filter { it.recognized }.groupBy { it.number }.forEach { (n, olds) ->
            val news = newByNumber.entries.firstOrNull { same(it.key, n) }?.value ?: return@forEach
            if (olds.size == 1 && news.size == 1) {
                val ok = titleKey(olds[0].name)
                val nk = titleKey(news[0].name)
                if (ok.isNotEmpty() && nk.isNotEmpty() && ok != nk && ok in newTitles) return@forEach
            }
            matches += Match(olds, news, Kind.EXACT)
            olds.forEach { usedOld += it.id }
            news.forEach { usedNew += it.id }
        }

        // 2. split: old whole N ↔ new N.x parts (no new N itself)
        old.filter { it.recognized && it.id !in usedOld && same(it.number, floor(it.number)) }
            .groupBy { it.number }
            .forEach { (n, olds) ->
                val parts = new.filter { it.recognized && it.id !in usedNew && floor(it.number) == n && !same(it.number, n) }
                if (parts.size < 2) return@forEach
                matches += Match(olds, parts.sortedBy { it.number }, Kind.SPLIT)
                olds.forEach { usedOld += it.id }
                parts.forEach { usedNew += it.id }
            }

        // 3. merged: old N.x parts ↔ new whole N
        new.filter { it.recognized && it.id !in usedNew && same(it.number, floor(it.number)) }
            .groupBy { it.number }
            .forEach { (n, news) ->
                val parts = old.filter { it.recognized && it.id !in usedOld && floor(it.number) == n && !same(it.number, n) }
                if (parts.size < 2) return@forEach
                matches += Match(parts.sortedBy { it.number }, news, Kind.MERGED)
                parts.forEach { usedOld += it.id }
                news.forEach { usedNew += it.id }
            }

        // 4. constant offset, only where titles agree (at least two agreeing pairs to trust it)
        var offset: Double? = null
        run {
            val oldLeft = old.filter { it.recognized && it.id !in usedOld && titleKey(it.name).isNotEmpty() }
            val newLeft = new.filter { it.recognized && it.id !in usedNew && titleKey(it.name).isNotEmpty() }
            val votes = HashMap<Double, Int>()
            for (o in oldLeft) {
                val k = titleKey(o.name)
                newLeft.filter { titleKey(it.name) == k }.singleOrNull()?.let { n ->
                    val d = Math.round((n.number - o.number) * 1000) / 1000.0
                    if (d != 0.0) votes[d] = (votes[d] ?: 0) + 1
                }
            }
            val best = votes.maxByOrNull { it.value } ?: return@run
            if (best.value < 2 || votes.count { it.value == best.value } > 1) return@run
            offset = best.key
            for (o in oldLeft) {
                if (o.id in usedOld) continue
                val n = newLeft.singleOrNull {
                    it.id !in usedNew && same(it.number, o.number + best.key) && titleKey(it.name) == titleKey(o.name)
                } ?: continue
                matches += Match(listOf(o), listOf(n), Kind.OFFSET)
                usedOld += o.id
                usedNew += n.id
            }
        }

        // 5. titles, one to one (covers unnumbered chapters such as "Prologue")
        run {
            val oldLeft = old.filter { it.id !in usedOld }.groupBy { titleKey(it.name) }
            val newLeft = new.filter { it.id !in usedNew }.groupBy { titleKey(it.name) }
            for ((k, os) in oldLeft) {
                if (k.isEmpty() || os.size != 1) continue
                val ns = newLeft[k] ?: continue
                if (ns.size != 1) continue
                val o = os.single()
                val n = ns.single()
                // both numbered but different, with no agreed offset: not reliable
                if (o.recognized && n.recognized) continue
                matches += Match(listOf(o), listOf(n), Kind.TITLE)
                usedOld += o.id
                usedNew += n.id
            }
        }

        // what each new chapter receives
        val transfers = mutableListOf<Transfer>()
        val history = LinkedHashMap<Long, Long>()
        val restarted = mutableListOf<Long>()
        for (m in matches) {
            val anyRead = m.old.any { it.read }
            val allRead = m.old.all { it.read }
            val bookmark = m.old.any { it.bookmark }
            val oneToOne = m.old.size == 1 && m.new.size == 1
            when (m.kind) {
                Kind.SPLIT -> m.new.forEachIndexed { i, n ->
                    transfers += Transfer(n.id, read = anyRead, bookmark = bookmark && i == 0, progress = null, dateFetch = null)
                }
                Kind.MERGED -> m.new.forEach { n ->
                    transfers += Transfer(n.id, read = allRead, bookmark = bookmark, progress = null, dateFetch = null)
                }
                else -> m.new.forEach { n ->
                    val src = m.old.maxByOrNull { if (it.read) Long.MAX_VALUE else it.lastPageRead } ?: m.old.first()
                    val keepProgress = novel && oneToOne && m.kind == Kind.EXACT && !anyRead && src.lastPageRead > 0 &&
                        titleKey(src.name) == titleKey(n.name)
                    transfers += Transfer(
                        n.id,
                        read = anyRead,
                        bookmark = bookmark,
                        progress = if (keepProgress) src.lastPageRead else null,
                        dateFetch = if (oneToOne) src.dateFetch else null,
                    )
                }
            }
            val target = m.new.first().id
            m.old.forEach { o ->
                history[o.id] = target
                if (!o.read && o.lastPageRead > 0) {
                    val kept = transfers.any { it.newId == target && it.progress != null }
                    if (!kept) restarted += o.id
                }
            }
        }

        return Result(
            matches = matches,
            unmatchedOld = old.filter { it.id !in usedOld },
            unmatchedNew = new.filter { it.id !in usedNew },
            offset = offset,
            transfers = transfers,
            historyMap = history,
            restartedInProgress = restarted,
            positionSafe = if (!novel) emptySet() else matches
                .filter { m ->
                    m.kind == Kind.EXACT && m.old.size == 1 && m.new.size == 1 &&
                        titleKey(m.old[0].name).let { it.isNotEmpty() && it == titleKey(m.new[0].name) }
                }
                .map { it.new[0].id }.toSet(),
        )
    }
}
