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

/** Nothing wrong is accepted automatically just to raise the match count. */
class BookIdentitySafeguardsTest {

    private fun auto(v: Verdict) = v == Verdict.VERIFIED || v == Verdict.STRONG

    @Test
    fun sequelsAndPartsAreNeverTheOriginal() {
        val local = Local("Solo Leveling", authors = listOf("Chugong"), kind = "MANHWA")
        val sequel = Candidate(0, listOf("Solo Leveling 2"), null, kind = "MANHWA", staff = listOf("Chugong"), ids = mapOf("mu" to "a"), providers = listOf("MangaUpdates"))
        assertFalse(auto(BookMatchRules.assess(local, sequel, listOf(sequel)).verdict))
        val season = Candidate(1, listOf("Solo Leveling Season 2"), "MANGA", "KR", staff = listOf("Chugong"))
        assertFalse(auto(BookMatchRules.assess(local, season, listOf(season)).verdict))
        // the other way round: the book is the sequel
        val original = Candidate(2, listOf("Solo Leveling"), "MANGA", "KR", staff = listOf("Chugong"))
        assertFalse(auto(BookMatchRules.assess(Local("Solo Leveling: Ragnarok", authors = listOf("Chugong"), kind = "MANHWA"), original, listOf(original)).verdict))
        val side = Candidate(3, listOf("Omniscient Reader Side Story"), "MANGA", "KR")
        assertFalse(auto(BookMatchRules.assess(Local("Omniscient Reader", kind = "MANHWA"), side, listOf(side)).verdict))
    }

    @Test
    fun remakesAreNeverTheOriginal() {
        val local = Local("Hunter x Hunter", kind = "MANGA")
        val remake = Candidate(1, listOf("Hunter x Hunter (2011)"), "MANGA", "JP")
        assertTrue(BookMatchRules.versionDiffers(local, remake))
        assertFalse(auto(BookMatchRules.assess(local, remake, listOf(remake)).verdict))
        val remastered = Candidate(2, listOf("The Beginning After the End Remastered"), "MANGA", "KR")
        assertFalse(auto(BookMatchRules.assess(Local("The Beginning After the End", kind = "MANHWA"), remastered, listOf(remastered)).verdict))
    }

    @Test
    fun oneContainingTheOtherIsNotEnoughForTwoCatalogs() {
        val local = Local("Solo Leveling: Ragnarok", kind = "MANHWA")
        val al = Candidate(105398, listOf("Solo Leveling"), "MANGA", "KR", ids = mapOf("al" to "105398"))
        val mb = Candidate(0, listOf("Solo Leveling"), null, kind = "MANHWA", ids = mapOf("mb" to "7", "al" to "105398"), providers = listOf("MangaBaka"))
        val best = BookMatchRules.best(local, BookMatchRules.cluster(listOf(al, mb)))
        assertTrue(best == null || !auto(best.second.verdict))
    }

    @Test
    fun shortGenericTitlesNeedMoreThanTheTitle() {
        val local = Local("Berserk", kind = "MANGA")
        val c = Candidate(1, listOf("Berserk"), "MANGA", "JP")
        assertNotEquals(Verdict.STRONG, BookMatchRules.assess(local, c, listOf(c)).verdict)
        // two catalogs agreeing (or the author) still identify it
        val two = c.copy(providers = listOf("AniList", "MangaUpdates"))
        assertEquals(Verdict.VERIFIED, BookMatchRules.assess(local, two, listOf(two)).verdict)
        assertTrue(BookMatchRules.distinctive("Vinland Saga"))
        assertFalse(BookMatchRules.distinctive("Love"))
        assertTrue(BookMatchRules.distinctive("進撃の巨人"))
    }

    @Test
    fun catalogsDisagreeingOnTheFormatIsNeverAutomatic() {
        val a = Candidate(0, listOf("Tower of God"), null, kind = "MANHWA", ids = mapOf("mu" to "abc1234"), providers = listOf("MangaUpdates"))
        val b = Candidate(0, listOf("Tower of God"), null, kind = "MANHUA", ids = mapOf("mu" to "abc1234", "md" to "m"), providers = listOf("MangaDex"))
        val w = BookMatchRules.cluster(listOf(a, b)).single()
        assertTrue(w.conflict)
        assertFalse(auto(BookMatchRules.assess(Local("Tower of God"), w, listOf(w)).verdict))
    }

    @Test
    fun similarTranslatedTitlesOfDifferentWorksStayForReview() {
        val local = Local("The Reincarnated Magician", kind = "MANGA")
        val a = Candidate(1, listOf("The Reincarnated Magician"), "MANGA", "JP", staff = listOf("Author One"))
        val b = Candidate(2, listOf("The Reincarnated Magician"), "MANGA", "JP", staff = listOf("Author Two"))
        assertEquals(Verdict.UNSURE, BookMatchRules.best(local, listOf(a, b))!!.second.verdict)
    }

    @Test
    fun titlesStayInTheLibrarysLanguage() {
        val names = listOf("Na Honjaman Level Up", "俺だけレベルアップな件", "나 혼자만 레벨업", "我独自升级", "Solo Leveling")
        assertEquals("Solo Leveling", BookMatchRules.displayName(Local("Solo Leveling"), names))
        assertEquals("나 혼자만 레벨업", BookMatchRules.displayName(Local("나 혼자만 레벨업"), names))
        assertEquals("我独自升级", BookMatchRules.displayName(Local("我独自升级"), names))
        // nothing close: the same script as the book (Chinese stays Chinese, never the Japanese name)
        assertEquals("我独自升级", BookMatchRules.displayName(Local("某本书"), names))
        assertEquals(BookMatchRules.Script.KANA, BookMatchRules.scriptOf("俺だけレベルアップな件"))
        assertEquals(BookMatchRules.Script.HAN, BookMatchRules.scriptOf("我独自升级"))
    }

    @Test
    fun catalogLinksForManualCorrection() {
        assertEquals(mapOf("mu" to "pb8uwds"), MugiBookIdentity.parseCatalogLink("https://www.mangaupdates.com/series/pb8uwds/solo-leveling"))
        assertEquals(mapOf("md" to "32d76d19-8a05-4db0-9fc2-e0b0648fe9d0"), MugiBookIdentity.parseCatalogLink("https://mangadex.org/title/32d76d19-8a05-4db0-9fc2-e0b0648fe9d0/solo-leveling"))
        assertEquals(mapOf("mal" to "121496"), MugiBookIdentity.parseCatalogLink("https://myanimelist.net/manga/121496/Na_Honjaman_Level_Up"))
        assertEquals(mapOf("al" to "105398"), MugiBookIdentity.parseCatalogLink("https://anilist.co/manga/105398"))
        assertEquals(mapOf("al" to "42"), MugiBookIdentity.parseCatalogLink("42"))
        assertNull(MugiBookIdentity.parseCatalogLink("solo leveling"))
    }

    @Test
    fun reportGroups() {
        fun m(s: MugiBookIdentity.Status, r: String = "") = MugiBookIdentity.Match(1, "x", null, s, "", reason = r)
        assertEquals(MugiBookIdentity.ReportGroup.DISCOVERY, MugiBookIdentity.groupOf(m(MugiBookIdentity.Status.STRONG)))
        assertEquals(MugiBookIdentity.ReportGroup.RETRY, MugiBookIdentity.groupOf(m(MugiBookIdentity.Status.UNMATCHED, "unreachable")))
        assertEquals(MugiBookIdentity.ReportGroup.NOT_FOUND, MugiBookIdentity.groupOf(m(MugiBookIdentity.Status.UNMATCHED, "not-found")))
        assertEquals(MugiBookIdentity.ReportGroup.UNCERTAIN, MugiBookIdentity.groupOf(m(MugiBookIdentity.Status.SUGGESTED)))
    }

    @Test
    fun catalogsAreAskedInTheOrderThatSuitsTheFormat() {
        fun first2(kind: String?, novel: Boolean = false, script: BookMatchRules.Script = BookMatchRules.Script.LATIN) =
            MugiBookIdentity.providerOrder(kind, novel, script).take(2)
        assertEquals(listOf("MyAnimeList", "AniList"), first2("MANGA"))
        assertEquals(listOf("MangaUpdates", "MangaBaka"), first2("MANHWA"))
        assertEquals(listOf("MangaUpdates", "MangaBaka"), first2("WEBTOON"))
        assertEquals(listOf("MangaUpdates", "MangaBaka", "MangaDex"), MugiBookIdentity.providerOrder("MANHUA", false, BookMatchRules.Script.LATIN).take(3))
        assertEquals(listOf("RanobeDB", "MyAnimeList", "AniList"), MugiBookIdentity.providerOrder("LIGHT_NOVEL", true, BookMatchRules.Script.LATIN).take(3))
        // novels: Webnovel for web novels, Novel Updates for translated ones, Royal Road for English originals
        assertEquals(listOf("Webnovel", "Novel Updates"), first2("WEB_NOVEL", novel = true))
        assertEquals("Novel Updates", MugiBookIdentity.providerOrder("WEB_NOVEL", true, BookMatchRules.Script.LATIN, flavor = MugiBookIdentity.NovelFlavor.TRANSLATED).first())
        assertEquals("Royal Road", MugiBookIdentity.providerOrder(null, true, BookMatchRules.Script.LATIN, flavor = MugiBookIdentity.NovelFlavor.ENGLISH_ORIGINAL).first())
        // without Smart Sort's type, the title's script decides
        assertEquals(listOf("MangaUpdates", "MangaBaka"), first2(null, script = BookMatchRules.Script.HANGUL))
        assertEquals(listOf("MyAnimeList", "AniList"), first2(null, script = BookMatchRules.Script.KANA))
        // every catalog is still a fallback; one whose last request failed goes last
        val all = MugiBookIdentity.providerOrder("MANGA", false, BookMatchRules.Script.LATIN, failing = { it == "MyAnimeList" })
        assertEquals("AniList", all.first())
        assertEquals("MyAnimeList", all.last())
        assertEquals(8, all.size)
    }

    @Test
    fun novelFlavourFromTheBooksOwnDetails() {
        assertEquals(MugiBookIdentity.NovelFlavor.TRANSLATED, MugiBookIdentity.novelFlavor("Lord of the Mysteries", listOf("Fantasy", "Chinese"), null))
        assertEquals(MugiBookIdentity.NovelFlavor.TRANSLATED, MugiBookIdentity.novelFlavor("诡秘之主", emptyList(), null))
        assertEquals(MugiBookIdentity.NovelFlavor.ENGLISH_ORIGINAL, MugiBookIdentity.novelFlavor("He Who Fights with Monsters", listOf("LitRPG", "Progression Fantasy"), null))
        assertEquals(MugiBookIdentity.NovelFlavor.OTHER, MugiBookIdentity.novelFlavor("A Story", listOf("Romance"), null))
    }

    @Test
    fun novelPluginDetails() {
        val desc = "A great story.\n\nAssociated Names\n诡秘之主\nGuimi Zhi Zhu\nLOTM\n\nType: Chinese Novel"
        assertEquals(listOf("诡秘之主", "Guimi Zhi Zhu", "LOTM"), MugiCatalogs.associatedNames(desc))
        val text = """[{"url":"/series/lord-of-the-mysteries/","title":"Lord of the Mysteries","author":"Cuttlefish That Loves Diving","desc":"Associated Names\n诡秘之主\n\nType: Chinese Novel","status":2}]"""
        val c = MugiCatalogs.parsePlugin(MugiCatalogs.NovelPlugin.NOVEL_UPDATES, text).single()
        assertEquals(mapOf("nu" to "/series/lord-of-the-mysteries/"), c.ids)
        assertEquals("NOVEL", c.kind)
        assertTrue("诡秘之主" in c.names)
        assertEquals(listOf("Cuttlefish That Loves Diving"), c.staff)
        assertTrue(MugiCatalogs.NovelPlugin.ROYAL_ROAD.matches("Royal Road"))
        assertTrue(MugiCatalogs.NovelPlugin.WEBNOVEL.matches("WebNovel"))
        assertFalse(MugiCatalogs.NovelPlugin.NOVEL_UPDATES.matches("Webnovel"))
    }

    @Test
    fun novelPlotMetadataStaysAttachedToItsOwnSourceId() {
        val text = """[{"url":"/fiction/123","title":"A Tale","desc":"A mage opens an inn"},{"url":"/fiction/456","title":"Another Tale"}]"""
        val hits = MugiCatalogs.parseNovelPlotHits(MugiCatalogs.NovelPlugin.ROYAL_ROAD, text)
        assertEquals(2, hits.size)
        assertEquals("/fiction/123", hits[0].candidate.ids["rr"])
        assertEquals("A mage opens an inn", hits[0].description)
        assertEquals("", hits[1].description)
        assertTrue(MugiCatalogs.parseNovelPlotHits(MugiCatalogs.NovelPlugin.ROYAL_ROAD, null).isEmpty())
    }

    @Test
    fun doujinshiIsNeverTheWork() {
        assertEquals("DOUJINSHI", BookMatchRules.kindOf("Doujinshi"))
        val dj = Candidate(0, listOf("Mushoku Tensei"), null, kind = "DOUJINSHI", ids = mapOf("mu" to "x"), providers = listOf("MangaUpdates"))
        assertEquals(Verdict.REJECTED, BookMatchRules.assess(Local("Mushoku Tensei"), dj, listOf(dj)).verdict)
    }
}
