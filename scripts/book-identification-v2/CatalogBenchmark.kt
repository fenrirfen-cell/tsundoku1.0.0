import eu.kanade.presentation.more.BookMatchRules as Rules
import eu.kanade.presentation.more.BookMatchRules.Candidate
import eu.kanade.presentation.more.BookMatchRules.Local
import eu.kanade.presentation.more.BookMatchRules.Verdict
import java.io.File

private fun grams(s: String): Set<String> = "  $s ".windowed(3).toSet()
private fun variants(s: String) = listOf(s, s.lowercase().replace("ou","o").replace("uu","u"), s.lowercase().replace(" wo "," o "), s.lowercase().replace("ō","o").replace("ū","u"), s.replace("-"," ")).map(Rules::compact).filter { it.length >= 3 }.distinct()
private fun decode(line: String) = line.split('\t').map { String(java.util.Base64.getDecoder().decode(it), Charsets.UTF_8) }
fun main(args: Array<String>) {
    val works = File(args[0]).readLines().map { decode(it) }.map { v ->
        Candidate(v[0].toInt().coerceAtLeast(0), v.drop(3), null, year=v[2].toIntOrNull(), kind=Rules.kindOf(v[1]), ids=mapOf("fixture" to v[0]), providers=listOf("Knowledge Base"))
    }
    val index = mutableMapOf<String, MutableList<Candidate>>()
    works.forEach { work -> work.names.map(Rules::compact).distinct().filter { it.length >= 2 }.forEach { index.getOrPut(it){mutableListOf()}.add(work) } }
    val gramIndex = index.mapValues { grams(it.key) }
    val metrics = linkedMapOf<String,IntArray>()
    for (line in File(args[1]).readLines()) {
        val v = decode(line); val kind=v[0]; val title=v[1]; val gold=v.drop(2).map(Rules::compact).filter{it.isNotEmpty()}.toSet()
        val novel=kind.endsWith("novel")
        val local=Local(title,isNovel=novel,kind=if(novel)"NOVEL" else kind.uppercase())
        val match: (Candidate)->Boolean = { c -> c.names.any{Rules.compact(it) in gold} && c.kind == local.kind }
        val indexed = works.any(match)
        val exact=index[Rules.compact(title)].orEmpty()
        val pool=if((if(args[2]=="fuzzy-compatible") exact.any{Rules.formatFits(local,it)} else exact.isNotEmpty()) || args[2]=="exact" || title.length<6) exact else {
            val qs=variants(title).map(::grams)
            val scores=mutableMapOf<String,Pair<Candidate,Double>>()
            gramIndex.forEach { (name,g) -> if(name.length>=3) {
                val score=qs.maxOfOrNull { q -> q.intersect(g).size.toDouble()/q.union(g).size } ?: 0.0
                if(score>=0.45) index.getValue(name).forEach { c -> if(score>(scores[c.key]?.second?:0.0)) scores[c.key]=c to score }
            } }
            (exact + scores.values.sortedWith(compareByDescending<Pair<Candidate,Double>>{it.second}.thenBy{it.first.key}).take(8).map{it.first}).distinctBy{it.key}
        }
        val b=Rules.best(local,pool); val auto=b?.second?.verdict in setOf(Verdict.VERIFIED,Verdict.STRONG)
        val correct=b?.first?.let(match)==true
        for(k in listOf(kind,"TOTAL")) {
            val m=metrics.getOrPut(k){IntArray(7)};m[0]++;if(indexed)m[1]++;if(correct)m[2]++;if(auto)m[3]++;if(auto&&!correct)m[4]++;if(!indexed&&!auto)m[5]++;if(pool.any(match))m[6]++
        }
        println("$kind | $title | indexed=$indexed | correct=$correct | auto=$auto | ${b?.first?.names?.firstOrNull()} | ${b?.second?.verdict}")
    }
    println("kind | total | indexed | top1 | auto | falseAuto | absentAbstain | retrieved")
    metrics.forEach{(k,m)->println("$k | ${m.joinToString(" | ")}")}
}
