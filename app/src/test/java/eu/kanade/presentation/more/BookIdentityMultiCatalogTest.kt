package eu.kanade.presentation.more

import eu.kanade.presentation.more.BookMatchRules.Candidate
import eu.kanade.presentation.more.BookMatchRules.Local
import eu.kanade.presentation.more.BookMatchRules.Verdict
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The multilingual, multi-catalog rules and the public catalogs' answers (sample responses, no network). */
class BookIdentityMultiCatalogTest {

    // ------------------------------------------------------------------ titles

    @Test
    fun cjkTitlesCompareByCharacter() {
        assertEquals(1.0, BookMatchRules.similarity("나 혼자만 레벨업", "나 혼자만 레벨업"))
        assertTrue(BookMatchRules.similarity("나혼자만레벨업", "나 혼자만 레벨업") >= 0.98)
        assertTrue(BookMatchRules.similarity("斗破苍穹", "斗破苍穹 第二季") >= 0.85)
        assertTrue(BookMatchRules.similarity("進撃の巨人", "鋼の錬金術師") < 0.3)
        // a Japanese title and an English one aren't compared (another name has to match)
        assertTrue(BookMatchRules.similarity("進撃の巨人", "Attack on Titan") < 0.1)
    }

    @Test
    fun romanisationSpacingAndPunctuation() {
        assertEquals(0.98, BookMatchRules.similarity("Na Honjaman Level Up", "Na Honja Man Level-Up"))
        assertTrue(BookMatchRules.similarity("Kimetsu no Yaiba", "Kimetsu no Yaiba: Official Coloring") >= 0.85)
        assertEquals(1.0, BookMatchRules.similarity("Spy & Family", "Spy and Family"))
    }

    @Test
    fun showsTheNameClosestToTheBooksTitle() {
        val local = Local("Solo Leveling")
        assertEquals("Solo Leveling", BookMatchRules.displayName(local, listOf("Na Honjaman Level Up", "Solo Leveling", "나 혼자만 레벨업")))
        // nothing close: a name in the book's own script
        assertEquals("Only I Level Up", BookMatchRules.displayName(Local("Solo Leveler"), listOf("나 혼자만 레벨업", "Only I Level Up")))
    }

    // ------------------------------------------------------------------ authors

    @Test
    fun placeholderAuthorsAreUnknownNotConflicting() {
        val c = Candidate(1, listOf("Omniscient Reader"), "MANGA", "KR", staff = listOf("Sing Shong", "Sleepy-C"))
        assertNull(BookMatchRules.authorsAgree(Local("Omniscient Reader", authors = listOf("Updating")), c))
        assertNull(BookMatchRules.authorsAgree(Local("Omniscient Reader", authors = listOf("Unknown", "-")), c))
        assertNull(BookMatchRules.authorsAgree(Local("Omniscient Reader", authors = listOf("Asura Scans")), c))
        assertFalse(BookMatchRules.isRealAuthor("N/A"))
        assertTrue(BookMatchRules.isRealAuthor("Chugong"))
    }

    @Test
    fun spellingAndScriptOfAuthorNames() {
        val c = Candidate(1, listOf("Solo Leveling"), "MANGA", "KR", staff = listOf("Chugong", "추공", "Jang Sung-Rak"))
        assertEquals(true, BookMatchRules.authorsAgree(Local("Solo Leveling", authors = listOf("Chu-Gong")), c))
        assertEquals(true, BookMatchRules.authorsAgree(Local("Solo Leveling", authors = listOf("Sung-Rak Jang")), c))
        assertEquals(true, BookMatchRules.authorsAgree(Local("Solo Leveling", authors = listOf("추공")), c))
        // only written in another script: can't be compared, so it isn't a conflict
        val latinOnly = Candidate(2, listOf("Solo Leveling"), "MANGA", "KR", staff = listOf("Chugong"))
        assertNull(BookMatchRules.authorsAgree(Local("Solo Leveling", authors = listOf("추공")), latinOnly))
        // a real, comparable, different name still rejects
        assertEquals(false, BookMatchRules.authorsAgree(Local("Solo Leveling", authors = listOf("Oda Eiichiro")), latinOnly))
    }

    // ------------------------------------------------------------------ formats

    @Test
    fun formatsAreNeverInterchangeable() {
        assertEquals("MANHWA", BookMatchRules.kindOf("Manhwa"))
        assertEquals("MANHUA", BookMatchRules.kindOf("manhua"))
        assertEquals("NOVEL", BookMatchRules.kindOf("light_novel"))
        assertEquals("ONESHOT", BookMatchRules.kindOf("one_shot"))
        val manhwaEntry = Candidate(0, listOf("Tower of God"), null, kind = "MANHWA", providers = listOf("MangaUpdates"))
        val novelEntry = Candidate(0, listOf("Tower of God"), null, kind = "NOVEL", providers = listOf("MangaUpdates"))
        assertEquals(2, BookMatchRules.formatCheck(Local("Tower of God", isNovel = true), manhwaEntry))
        assertEquals(2, BookMatchRules.formatCheck(Local("Tower of God"), novelEntry))
        // a guessed kind that differs keeps it for review; your own kind rejects
        assertEquals(1, BookMatchRules.formatCheck(Local("Tower of God", kind = "MANGA"), manhwaEntry))
        assertEquals(2, BookMatchRules.formatCheck(Local("Tower of God", kind = "MANGA", kindSure = true), manhwaEntry))
        val a = BookMatchRules.assess(Local("Tower of God", kind = "MANGA"), manhwaEntry, listOf(manhwaEntry))
        assertNotEquals(Verdict.VERIFIED, a.verdict)
        assertNotEquals(Verdict.STRONG, a.verdict)
    }

    // ------------------------------------------------------------------ several catalogs

    @Test
    fun catalogsMergeByTheirIds() {
        val al = Candidate(105398, listOf("Na Honjaman Level Up", "Solo Leveling"), "MANGA", "KR", 2018, listOf("Chugong"), ids = mapOf("al" to "105398", "mal" to "121496"))
        val mb = Candidate(0, listOf("Solo Leveling"), null, kind = "MANHWA", ids = mapOf("mb" to "7", "al" to "105398", "mu" to "pb8uwds"), providers = listOf("MangaBaka"))
        val mu = Candidate(0, listOf("Solo Leveling", "Only I Level Up"), null, kind = "MANHWA", ids = mapOf("mu" to "pb8uwds"), providers = listOf("MangaUpdates"))
        val other = Candidate(999, listOf("Solo Leveling: Ragnarok"), "MANGA", "KR", ids = mapOf("al" to "999"))
        val works = BookMatchRules.cluster(listOf(al, mb, mu, other))
        assertEquals(2, works.size)
        val w = works.first { it.id == 105398 }
        assertEquals(setOf("AniList", "MangaBaka", "MangaUpdates"), w.providers.toSet())
        assertTrue("Only I Level Up" in w.names)
        assertEquals("pb8uwds", w.ids["mu"])
    }

    @Test
    fun twoDifferentAniListEntriesAreNeverMerged() {
        val a = Candidate(1, listOf("X"), "MANGA", ids = mapOf("al" to "1", "mal" to "5"))
        val b = Candidate(2, listOf("X"), "MANGA", ids = mapOf("al" to "2", "mal" to "5"), providers = listOf("Kitsu"))
        assertEquals(2, BookMatchRules.cluster(listOf(a, b)).size)
    }

    @Test
    fun knowledgeBaseMapsLinkCatalogsToAniList() {
        val mal = Candidate(0, listOf("Berserk"), null, kind = "MANGA", ids = mapOf("mal" to "2"), providers = listOf("MyAnimeList"))
        val mu = Candidate(0, listOf("Berserk"), null, kind = "MANGA", ids = mapOf("mu" to "pb8uwds"), providers = listOf("MangaUpdates"))
        val works = BookMatchRules.cluster(listOf(mal, mu), malToAl = mapOf(2L to 30002), muToAl = mapOf(BookMatchRules.muNumeric("pb8uwds")!! to 30002))
        assertEquals(1, works.size)
        assertEquals(30002, works.single().id)
        // MangaUpdates' old short numeric ids aren't today's ids
        assertNull(BookMatchRules.muNumeric("1234"))
        assertEquals(15180124327L, BookMatchRules.muNumeric("15180124327"))
    }

    @Test
    fun twoCatalogsAgreeingVerifiesWithoutAuthors() {
        val local = Local("Omniscient Reader's Viewpoint", authors = listOf("Updating"), kind = "MANHWA")
        val al = Candidate(119257, listOf("Jeonjijeok Dokja Sijeom", "Omniscient Reader's Viewpoint"), "MANGA", "KR", ids = mapOf("al" to "119257"))
        val mu = Candidate(0, listOf("Omniscient Reader's Viewpoint"), null, kind = "MANHWA", ids = mapOf("mu" to "x1y2z3a", "al" to "119257"), providers = listOf("MangaBaka"))
        val works = BookMatchRules.cluster(listOf(al, mu))
        assertEquals(Verdict.LIKELY, BookMatchRules.best(local, works)!!.second.verdict)
    }

    @Test
    fun exactTitleAloneIsStrongNotVerified() {
        val local = Local("Vinland Saga", kind = "MANGA")
        val c = Candidate(30642, listOf("Vinland Saga"), "MANGA", "JP", ids = mapOf("al" to "30642"))
        assertEquals(Verdict.LIKELY, BookMatchRules.assess(local, c, listOf(c)).verdict)
        // without the search (rivals unchecked) it's only a suggestion
        assertNotEquals(Verdict.STRONG, BookMatchRules.assess(local, c, null).verdict)
        // a same-named rival keeps it for review
        val rival = Candidate(1, listOf("Vinland Saga"), "MANGA", "JP", ids = mapOf("al" to "1"))
        assertEquals(Verdict.UNSURE, BookMatchRules.assess(local, c, listOf(c, rival)).verdict)
    }

    @Test
    fun aWorkWithoutAniListIsStillAWork() {
        val local = Local("Some Manhua", kind = "MANHUA")
        val mu = Candidate(0, listOf("Some Manhua"), null, kind = "MANHUA", ids = mapOf("mu" to "abcdefg"), providers = listOf("MangaUpdates"))
        val md = Candidate(0, listOf("Some Manhua"), "MANGA", kind = "MANHUA", ids = mapOf("md" to "u", "mu" to "abcdefg"), providers = listOf("MangaDex"))
        val best = BookMatchRules.best(local, BookMatchRules.cluster(listOf(mu, md)))!!
        assertEquals(0, best.first.id)
        assertEquals(Verdict.LIKELY, best.second.verdict)
    }

    // ------------------------------------------------------------------ catalog answers (sample responses)

    @Test
    fun aniListAnswer() {
        val text = """{"data":{"Page":{"media":[{"id":105398,"idMal":121496,"format":"MANGA","countryOfOrigin":"KR",
            "title":{"romaji":"Na Honjaman Level Up","english":"Solo Leveling","native":"나 혼자만 레벨업"},"synonyms":["Only I Level Up"],
            "startDate":{"year":2018},"coverImage":{"medium":"c"},"staff":{"edges":[{"role":"Original Story","node":{"name":{"full":"Chugong","native":"추공","alternative":[]}}},
            {"role":"Translator","node":{"name":{"full":"Someone","native":null,"alternative":[]}}}]}}]}}}"""
        val c = MugiCatalogs.parseAniList(text).single()
        assertEquals(105398, c.id)
        assertEquals("121496", c.ids["mal"])
        assertEquals("MANHWA", c.kind)
        assertEquals("Solo Leveling", c.names.first())
        assertEquals(listOf("Chugong", "추공"), c.staff)
    }

    @Test
    fun mangaBakaAnswerListsOtherCatalogs() {
        val o = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"id":7,"type":"manhwa","titles":[{"language":"en","traits":[],"title":"Solo Leveling","is_primary":true},{"language":"ko","traits":["native"],"title":"나 혼자만 레벨업","is_primary":false}],
            "authors":["Chugong"],"artists":["DUBU"],"published":{"start_date":"2018-03-04"},"cover":{"x250":{"x1":"u"}},
            "source":{"anilist":{"id":105398},"my_anime_list":{"id":121496},"manga_updates":{"id":"pb8uwds"},"mangadex":{"id":"32d76d19-8a05-4db0-9fc2-e0b0648fe9d0"}}}""",
        ) as kotlinx.serialization.json.JsonObject
        val c = MugiCatalogs.parseMangaBaka(o)!!
        assertEquals(105398, c.id)
        assertEquals("MANHWA", c.kind)
        assertEquals("pb8uwds", c.ids["mu"])
        assertEquals(2018, c.year)
        assertTrue("나 혼자만 레벨업" in c.names)
    }

    @Test
    fun mangaBakaNativeAndSecondaryTitles() {
        val o = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"id":871,"type":"manhua","title":"Martial Peak","native_title":"武炼巅峰","romanized_title":"Wu Lian Dianfeng","secondary_titles":{"unknown":[{"title":"Wu Lian Dian Feng"}]},"description":"A public synopsis."}""",
        ) as kotlinx.serialization.json.JsonObject
        val c = MugiCatalogs.parseMangaBaka(o)!!
        assertTrue("武炼巅峰" in c.names)
        assertTrue("Wu Lian Dian Feng" in c.names)
        assertEquals("A public synopsis.", c.synopsis)
    }

    @Test
    fun mangaUpdatesAnswer() {
        val text = """{"results":[{"record":{"series_id":15180124327,"title":"Solo Leveling","type":"Manhwa","year":"2018","image":{"url":{"thumb":"t"}}},"hit_title":"Only I Level Up"}]}"""
        val c = MugiCatalogs.parseMangaUpdatesSearch(text).single()
        assertEquals("15180124327", c.ids["mu"])
        assertEquals("MANHWA", c.kind)
        assertEquals(listOf("Solo Leveling", "Only I Level Up"), c.names)
    }

    @Test
    fun mangaDexAnswer() {
        val o = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"id":"32d76d19-8a05-4db0-9fc2-e0b0648fe9d0","attributes":{"title":{"en":"Solo Leveling"},"altTitles":[{"ko":"나 혼자만 레벨업"},{"ko-ro":"Na Honjaman Level Up"}],
            "links":{"al":"105398","mal":"121496","mu":"pb8uwds","kt":"41301"},"originalLanguage":"ko","year":2018},
            "relationships":[{"type":"author","attributes":{"name":"Chugong"}},{"type":"cover_art"}]}""",
        ) as kotlinx.serialization.json.JsonObject
        val c = MugiCatalogs.parseMangaDex(o)!!
        assertEquals(105398, c.id)
        assertEquals("MANHWA", c.kind)
        assertEquals(listOf("Chugong"), c.staff)
        assertEquals("41301", c.ids["kt"])
    }

    @Test
    fun myAnimeListAndKitsuAnswers() {
        val mal = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"id":121496,"title":"Na Honjaman Level Up","alternative_titles":{"synonyms":["Only I Level Up"],"en":"Solo Leveling","ja":"俺だけレベルアップな件"},
            "media_type":"manhwa","start_date":"2018-03-04","authors":[{"node":{"first_name":"","last_name":"Chugong"},"role":"Story"}]}""",
        ) as kotlinx.serialization.json.JsonObject
        val m = MugiCatalogs.parseMal(mal)!!
        assertEquals("MANHWA", m.kind)
        assertEquals(listOf("Chugong"), m.staff)
        assertTrue("Solo Leveling" in m.names)
        val kitsu = """{"data":[{"id":"41301","attributes":{"canonicalTitle":"Solo Leveling","titles":{"en":"Solo Leveling","ko_kr":"나 혼자만 레벨업"},
            "abbreviatedTitles":[],"subtype":"manhwa","startDate":"2018-03-04"},"relationships":{"mappings":{"data":[{"type":"mappings","id":"9"}]}}}],
            "included":[{"id":"9","type":"mappings","attributes":{"externalSite":"anilist/manga","externalId":"105398"}}]}"""
        val k = MugiCatalogs.parseKitsu(kitsu).single()
        assertEquals(105398, k.id)
        assertEquals("MANHWA", k.kind)
    }
    @Test
    fun smartSortRequiresTwoIndependentCategoryObservations() {
        val al = Candidate(1, listOf("Fixture"), "MANGA", "KR", ids = mapOf("al" to "1"))
        val mu = Candidate(1, listOf("Fixture"), "MANGA", kind = "MANHWA", providers = listOf("MangaUpdates"))
        val mb = mu.copy(providers = listOf("MangaBaka"))
        assertEquals("MANHWA", BookMatchRules.corroboratedKind(BookMatchRules.cluster(listOf(al, mu)).single()))
        assertNull(BookMatchRules.corroboratedKind(BookMatchRules.cluster(listOf(al, mb)).single()))
        assertNull(BookMatchRules.corroboratedKind(BookMatchRules.cluster(listOf(al, mu.copy(kind = "MANHUA"))).single()))
        assertNull(BookMatchRules.corroboratedKind(al))
    }
}
