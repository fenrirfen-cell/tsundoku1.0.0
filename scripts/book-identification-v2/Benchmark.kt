import eu.kanade.presentation.more.BookMatchRules
import eu.kanade.presentation.more.BookMatchRules.Local
import eu.kanade.presentation.more.BookMatchRules.Candidate
import eu.kanade.presentation.more.BookMatchRules.Verdict

private data class Trial(val name: String, val local: Local, val candidates: List<Candidate>, val expected: Int?)
private fun entry(id: Int, title: String, kind: String = "MANGA", author: String = "", aliases: List<String> = emptyList(), year: Int? = null, providers: List<String> = listOf("AniList")) =
    Candidate(id, listOf(title) + aliases, if (kind == "NOVEL") "NOVEL" else "MANGA", kind = kind, staff = listOf(author), year = year, providers = providers)

fun main() {
    check(BookMatchRules.compact("[Oshi No Ko]") == BookMatchRules.compact("Oshi No Ko"))
    check(BookMatchRules.compact("A Story (The Lost Kingdom)") != BookMatchRules.compact("A Story (The Final Kingdom)"))
    check(BookMatchRules.compact("A Story (Official)") == BookMatchRules.compact("A Story"))

    val local = Local("The Horizon", authors=listOf("JH"), kind="MANHWA")
    val al = entry(17,"The Horizon","MANHWA","JH")
    val mu = entry(17,"The Horizon","MANHWA","JH",providers=listOf("MangaUpdates"))
    fun verdict(vararg c: Candidate) = BookMatchRules.best(local, BookMatchRules.cluster(c.toList()))?.second?.verdict
    check(verdict(al,mu) == Verdict.VERIFIED)
    check(verdict(al,mu.copy(staff=listOf("Different Author"))) != Verdict.VERIFIED)
    check(verdict(al,mu.copy(names=listOf("The Horizon 2"))) != Verdict.VERIFIED)
    check(verdict(al.copy(providers=listOf("AniList","MangaUpdates"))) != Verdict.VERIFIED)
    check(verdict(al,al) != Verdict.VERIFIED)
    check(BookMatchRules.cluster(listOf(al.copy(ids=mapOf("mal" to "88"))), mapOf(88L to 99)).single().conflict)
    val muNumeric = "19455438921"
    val muSlug = "8xr9kqx"
    check(BookMatchRules.sameCatalogId("mu",muNumeric,muSlug))
    check(!BookMatchRules.sameCatalogId("mal",muNumeric,muSlug))
    val linked = BookMatchRules.cluster(listOf(
        entry(0,"Martial Peak","MANHUA",providers=listOf("MangaUpdates")).copy(ids=mapOf("mu" to muNumeric)),
        entry(104494,"Martial Peak","MANHUA",providers=listOf("MangaBaka")).copy(ids=mapOf("mu" to muSlug))
    ))
    check(linked.size == 1 && !linked.single().conflict)
    val web = BookMatchRules.webSerialSuggestion("Worm","Worm","fiction web-serialised novel about people with superpowers","Q29471598")!!
    check(BookMatchRules.assess(Local("Worm",isNovel=true),web,listOf(web)).verdict == Verdict.LIKELY)
    check(BookMatchRules.webSerialSuggestion("Worm","Worm","family name","Q18395450")==null)
    check(BookMatchRules.webSerialSuggestion("Worm","Worm","comic adaptation of a web novel","Q123")==null)
    check(BookMatchRules.webSerialSuggestion("Worm","Different title","web novel","Q123")==null)
    check(BookMatchRules.webSerialSuggestion("Worm","Worm","web novel","invalid")==null)
    check(!BookMatchRules.needsWebSerialFallback(Local("Worm",isNovel=true),listOf(web)))
    check(!BookMatchRules.needsWebSerialFallback(Local("Worm"),emptyList()))
    val trials = listOf(
        Trial("manga typo", Local("Shingeki no Kyojn"), listOf(entry(1,"Shingeki no Kyojin"),entry(2,"Shingeki no Kyojin Before the Fall")),1),
        Trial("manhwa typo", Local("Solo Levelling",kind="MANHWA"), listOf(entry(3,"Solo Leveling","MANHWA"),entry(4,"Solo Leveling Ragnarok","MANHWA")),3),
        Trial("manhua typo", Local("Martal Peak",kind="MANHUA"),listOf(entry(5,"Martial Peak","MANHUA"),entry(6,"Martial Universe","MANHUA")),5),
        Trial("manga alias", Local("Hoshi no Samidare"),listOf(entry(7,"Lucifer and the Biscuit Hammer",aliases=listOf("Hoshi no Samidare")),entry(8,"Lucifer")),7),
        Trial("manhua native", Local("狐妖小红娘",kind="MANHUA"),listOf(entry(9,"Fox Spirit Matchmaker","MANHUA",aliases=listOf("狐妖小红娘"))),9),
        Trial("manhwa native", Local("나 혼자만 레벨업",kind="MANHWA"),listOf(entry(10,"Solo Leveling","MANHWA",aliases=listOf("나 혼자만 레벨업"))),10),
        Trial("light novel vs manga",Local("Spice and Wolf",isNovel=true),listOf(entry(11,"Spice and Wolf"),entry(12,"Spice and Wolf","NOVEL")),12),
        Trial("web novel alias",Local("Lord of the Mysteries",isNovel=true),listOf(entry(13,"Lord of Mysteries","NOVEL",aliases=listOf("Lord of the Mysteries")),entry(14,"Lord of Mysteries")),13),
        Trial("author distinguishes",Local("Wind Breaker",authors=listOf("Jo Yongseok"),kind="MANHWA"),listOf(entry(15,"Wind Breaker","MANHWA","Jo Yongseok"),entry(16,"Wind Breaker","MANGA","Satoru Nii")),15),
        Trial("independent exact",Local("The Horizon",authors=listOf("JH"),kind="MANHWA"),BookMatchRules.cluster(listOf(entry(17,"The Horizon","MANHWA","JH"),entry(17,"The Horizon","MANHWA","JH",providers=listOf("MangaUpdates")))),17),
        Trial("unindexed empty",Local("Unindexed original serial",isNovel=true),emptyList(),null),
        Trial("unindexed unrelated",Local("The Wandering Inn",isNovel=true),listOf(entry(18,"The King's Avatar","NOVEL")),null),
        Trial("wrong author",Local("The Horizon",authors=listOf("JH")),listOf(entry(19,"The Horizon",author="Other Author")),null),
        Trial("wrong adaptation",Local("Omniscient Reader",isNovel=true),listOf(entry(20,"Omniscient Reader","MANHWA")),null),
        Trial("ambiguous same title",Local("Monster"),listOf(entry(21,"Monster"),entry(22,"Monster")),null),
        Trial("wrong edition",Local("Example Story (2024)",year=2024),listOf(entry(23,"Example Story (2001)",year=2001)),null),
        Trial("aggregator-only",Local("Unindexed original serial"),listOf(entry(24,"Unindexed original serial",providers=listOf("MangaBaka","Knowledge Base"))),null),
        Trial("unindexed near-title",Local("Silver Lantern Chronicle"),listOf(entry(25,"Silver Lantern Chronicles")),null)
    )
    var top=0; var known=0; var accepted=0; var wrong=0; var correct=0; var negative=0; var safe=0
    for(t in trials) {
        val b=BookMatchRules.best(t.local,t.candidates)
        val auto=b?.second?.verdict in setOf(Verdict.VERIFIED,Verdict.STRONG)
        if(t.expected!=null) { known++; if(b?.first?.id==t.expected) top++ }
        else { negative++; if(!auto) safe++ }
        if(auto) { accepted++; if(t.expected!=null && b?.first?.id==t.expected) correct++ else wrong++ }
        println("${t.name}: expected=${t.expected} top=${b?.first?.id} verdict=${b?.second?.verdict}")
    }
    println("known top1=$top/$known; automatic correct=$correct/$accepted; false automatic=$wrong; negative abstention=$safe/$negative; total=${trials.size}")
}
