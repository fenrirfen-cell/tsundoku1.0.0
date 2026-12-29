# Beta 80, part B: source pages, rows from the sites, new Home
General rules and the owner's wishes: `docs/beta79/HANDOFF.md`. Pictures: `docs/beta80/mockups/`. No build and no release without a clear yes. Push only to your own branch, made from `beta79-test`.
Branch: `beta80-sources`. Comes after part A (both touch `MugiReadHome.kt`).

## Approved looks
`tap-an-extension` (source page), `rows-everywhere` (a source we can't read, the page behind ›), `home-mixed` (Home + Edit Home).

## Done in code, used by no screen yet (`ui/browse/frontpage/`)
- `MugiFrontRows.read(html, base, known)` = rows of a site's own front page. Tested on ~70 real pages (not in the repo). Pure, no network.
- `MugiRowPlan`: `kind`, `plain` (clean names), `page(rows, has)` = order + look (BIG, LIST, COVERS, GENRES) and filling up to 4 rows; `mix()` = Home with all sources in turn, books on 2+ sources first, never twice.
- `MugiBookAddress.learn` = how a source saves its books; without it books don't open.
- `MugiFrontLoad.rows(source)` = one visit, 30 min, old rows stay, all the waiting rules. `last(id)` = show at once.
Trials in Python + how to run them without a build: `docs/beta80/row-checker/`.

## Built Dec 28 ~23:55 (branch beta79-test, build passed, see HANDOFF for the test phone)
- `frontpage/MugiShelves.kt`: `MugiShelfBook`, `MugiShelf`, `MugiShelfFill` (a source's own lists, genres, finished), `MugiSourceShelves` (one source's page), `MugiHomeMix` (Home with all sources; last time's books in prefs `mugi_home_mix`).
- `frontpage/MugiBookFacts.kt`: writer, story, rating, status from AniList, 10 names in one question, only exactly the same name, kept 14 days.
- `presentation/browse/MugiShelfViews.kt`: big cards, list lines, covers, genre buttons. `MugiSourceHome.kt`: the source page.
- `ui/browse/MugiShelfScreen.kt`: the page behind the arrow (by day / covers, more pages by itself, choice remembered).
- `MugiReadHome.kt`: `HomeMix`, `EditHome`, `MugiHomeRows.together/order/hidden`. New installs start Together, an updated app starts By source.
- `MugiFrontLoad`: rows also remembered after closing the app (prefs `mugi_front_rows`).
- Filter of a source on Home is in the menu on top. Files on this phone keep Popular / Latest / Filter.
- Test: `mugi-screens.yml` with only=src80, made-up sites in `.github/scripts/mugi_fake_sites.py`.

## Still open
1. The site's own "More" page behind an arrow isn't used yet: the row's books come first, then the source's popular/latest/genre/finished list.
2. A big card whose book AniList doesn't know has no story (could be read from the book's page, slowly).
3. 18+ covers: offer to the owner still unanswered (plain tile with a switch). Genre buttons for adults are at the end.
4. Not tried with real sites on a phone.

## Findings
## Row checker, round 2 (Dec 28 ~19:35) - REAL saved front pages, still NOT in the app
- 62 saved front pages of manga sites (public test fixtures: github shirokun20/kuron-mobile packages/kuron_generic/test/integration/fixtures, ito-community/sources, a few others), in /tmp/fx/pages (not kept; adult-only sites and cut-off pages left out). Runner /tmp/fx/run.py, quality /tmp/fx/q.py; checker row-checker/front_rows.py (v1 kept as front_rows_v1.py).
- v1: 33 of 67 pages gave 2+ rows. v2: 50 of 62 gave 2+; 10 gave one; 2 none. 33 gave 3+. "Latest"-like row on 47, "Popular"-like on 44. 2,402 books, 1,794 with a chapter; ~34 titles look different from the link (most are just other names). The rules were tuned on these same pages, so expect lower on new sites.
- What v2 does: walks down the page; the biggest box holding ONE book = that book; nearest heading (or short plain label) before a run of books = row name. Handles books in groups of 2-3 (Madara), hidden tabs, hero sliders ("Featured"), caps names, site name as heading, duplicate rows, news/genres/ads/coins/order by. Max 8 rows, 30 books, min 4, 60% covers.
- Known books for the link shape: taken from the page here; the app uses the source's own popular list (better).
- Madara (85 of 487 English manga add-ons) and MangaThemesia (22) share two site designs, both read well here.
- TODO: name lost -> if books have chapter + time call it "Latest updates" (manhuanext). Novels: only ONE novel page tested. Weeb Central's real page not tested (only my copy of its shape). Pages built by JavaScript (Asura, MangaFire) -> filter rows. Port to Kotlin/jsoup with these tests; needs small made-up fixtures, don't copy sites' pages into the repo.

## Row checker, round 3 (Dec 28 ~19:50) - still NOT in the app
- WEEB CENTRAL: real page opened. Without a browser running it, the page holds Hot Updates 12, Latest Updates 32, Recently Added 10 (titles only), Recommendations 15; History and Hot Series are empty (filled in later by the site). Test test_weeb_central_real_shape copies its real nesting with made-up books: 4 rows found.
- NEW: covers learned from the book's id (Weeb Central: cover/fallback/<ID>.jpg). If 8+ books on the page and 90% of those with covers follow the same pattern, rows with only titles get covers too (Recently Added). In the app: check the first one loads before showing the row.
- Unseen English front pages (not used for tuning): asura 2 rows, freewebnovel 4, mangakatana 2, wuxia.click 2, demonicscans 1 = 4 of 5 with 2+. Asura works when the page comes complete (another saved copy had nothing).
- NOVELS: freewebnovel front 4 rows; list pages of novelfull, novgo, novelbin, lightnovelpub read right. Books right under the site address (/book-name.html) handled. Scribble Hub and Novelhall lists: my test couldn't tell which links are books (the app will know from the plugin).
- Heading names: buttons/tabs inside headings dropped, sentences -> "Featured" or "Latest updates", reviews/saved/notifications skipped. 6 tests pass.

## HOME, research + new design (Dec 28 ~19:40) - home-mixed.png (/tmp/m2/hm.py), WAITING FOR A YES, nothing built
- Owner: "need to make it more better since this is what people will see when they open the app".
- Measured with 53 saved real front pages, random groups of 6 sources: about 18% of the books on a stacked Home are repeats. Mixed (one from each source in turn, books on 2+ of your sources first, never twice on the page): 0 repeats, Popular + Latest there 94% with 2 sources, 100% with 4+. tools/home.py, tools/mix.py.
- Design: "Together" (new default for NEW users) = Popular now (big cards), Just updated (list), New series (covers), Genres, Recommended; small source icon on covers, source name under. "By source" = like today / home-edit-rows.png. Existing users keep what they have until they pick. ⋯ > Edit Home: Together/By source + drag + switches.
- Rows with under 4 books are left out. Same title spelled differently can still repeat; AniList id match later. Books already in Library keep the red mark (hidden while Keep closed is on). Loads last time's books first.
- OWNER Dec 28 19:33: Home mixed (home-mixed.png) "Look good" = APPROVED. Now improve the rows everywhere else (source pages, AniList, See all).

## Rows on source pages (Dec 28 ~19:50) - rows-everywhere.png (/tmp/m2/ra.py), WAITING FOR A YES, nothing built
- front_rows.py now has kind(), plain_name(), page(): one row of big cards (Featured, else Recommended, else Popular), then one list with chapters (Latest), the rest covers. Pages with under 4 rows are filled from the source's own filters (Popular, Latest, Genres, Finished), only if that source has them. On 65 saved pages: every page 4+ rows; 70 different row names became 29. In the app the filled ones depend on the source's real filters.
- Arrow: the site's own "More" page when the row has one (54 of 181 rows), else the matching list of the source (popular/latest/filter), else a page with only the row's own books. No arrow if there's nothing more.
- See all page: list with days for updates, 3 covers across for the rest, button top right switches list/covers (remembered), scrolls on by itself, no "Everything".
- OWNER Dec 28 19:48: rows-everywhere.png "Look good but improve and research" = APPROVED look. Next: Kotlin port of the checker, tested on the saved pages.

## App version of the checker (Dec 28 ~20:00) - in the Library's code, committed locally only, NOT built, NOT wired to any screen
- app/src/main/java/eu/kanade/tachiyomi/ui/browse/frontpage/MugiFrontRows.kt (reads a page) and MugiRowPlan.kt (kinds, plain names, look/order, fill rows, mix for Home). Tests: app/src/test/.../browse/MugiFrontRowsTest.kt (6, made-up books).
- Compiled here with the local Kotlin + jsoup 1.23.1 built from its official source: same rows as the Python trial on 70 of 70 saved pages, 2,674 titles, 7 differ slightly. ~18 ms a page here, worst 219 ms (a phone is slower: run off the main thread).
- Still to write: the loader (source's own client, once a day, saved result, old rows stay on failure, first cover must load, 18+ hidden), turning Books into the app's manga entries, the screens.

## Books from the rows must open (Dec 28 ~20:10) - code, committed locally only, NOT built, not wired
- FOUND: sources save a book in different ways ("/series/ID/Name", only "ID", whole address...). A row's book saved the wrong way would NOT open. MugiBookAddress.kt learns the way from the source's own popular books and only uses it when it fits ALL of them, else no front-page rows (filter rows instead). 2 tests pass here.
- About 50 of 487 English manga add-ons keep something extra with a book (memo): skipped, filter rows.
- MugiFrontLoad.kt (syntax checked only, NOT compiled): one visit with the source's own client; kept 30 min (NOT once a day: Latest would be old); site with nothing = asked again after 12 h; error = 10 min; old rows stay. Books already known from Popular are reused. Max 4 MB, 20 s. Remembering rows after the app is closed: still to do.
- Still to do: wire into Home/source page/arrow page, first cover check, 18+ hidden, More page opening.

## Problem hunt in the new rows (Dec 28 ~20:25) - code, committed locally only, NOT built
Measured on 2,669 books from 68 saved pages, all fixed in MugiFrontRows.kt / MugiFrontLoad.kt:
- Small covers: 1,254 books only had a small copy or could have a bigger one (38 sites) -> biggest of srcset; "-125x180" and "?resize=" removed, used only after the first two full-size ones really open.
- "Loading" picture on many books = no cover. Vol. shown instead of the chapter. Time taken from the title. "- Update" glued to names. Names cut off with "...". Spaces in cover addresses.
- One site in several languages (source.lang all, or another language on the same host) -> no front-page rows (could be the wrong language).
- Site moved to another address -> no front-page rows. Books under 2-3 different words (/manga, /novel) handled.
- Home + source page at the same time = one visit. No internet: tried again after 20 s, not 10 min. Robot checks/errors: 10 min. Nothing found: 2 h (was 12 h).
- Changing a source's settings forgets its rows.
- Two mistakes in the loader found by reading the app's own code (a function that doesn't exist, wrong error type). The loader is still only syntax-checked: needs a real compile.
