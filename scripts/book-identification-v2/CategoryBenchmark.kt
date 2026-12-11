import eu.kanade.presentation.more.BookMatchRules
import eu.kanade.presentation.more.BookMatchRules.Candidate

fun main() {
    fun c(provider: String, kind: String? = null, country: String? = null, format: String? = "MANGA") =
        Candidate(0, listOf("Fixture"), format, country = country, kind = kind, providers = listOf(provider))
    fun merged(vararg observations: Candidate) = observations.first().copy(observations = observations.toList())
    val cases = listOf(
        "Japanese agreement" to (merged(c("AniList", country = "JP"), c("MangaUpdates", "MANGA")) to "MANGA"),
        "Korean agreement" to (merged(c("AniList", country = "KR"), c("MangaUpdates", "MANHWA")) to "MANHWA"),
        "Chinese agreement" to (merged(c("AniList", country = "CN"), c("MangaUpdates", "MANHUA")) to "MANHUA"),
        "novel subtype unknown" to (merged(c("AniList", format = "NOVEL"), c("RanobeDB", "NOVEL", format = "NOVEL")) to "NOVEL"),
        "wrong origin" to (merged(c("AniList", country = "JP"), c("MangaUpdates", "MANHWA")) to null),
        "adaptation disagreement" to (merged(c("AniList", format = "NOVEL"), c("MangaUpdates", "MANGA")) to null),
        "one source repeated" to (merged(c("AniList", country = "KR"), c("AniList", country = "KR")) to null),
        "aggregator not independent" to (merged(c("AniList", country = "KR"), c("MangaBaka", "MANHWA")) to null),
        "untyped catalog" to (merged(c("AniList", country = "KR"), c("Kitsu")) to null),
        "one catalog only" to (c("AniList", country = "KR") to null),
    )
    var correct = 0
    cases.forEach { (name, pair) ->
        val (candidate, expected) = pair
        val actual = BookMatchRules.corroboratedKind(candidate)
        println("$name: expected=$expected actual=$actual")
        if (actual == expected) correct++
    }
    println("Correct category/abstention: $correct/${cases.size}")
    check(correct == cases.size)
}
