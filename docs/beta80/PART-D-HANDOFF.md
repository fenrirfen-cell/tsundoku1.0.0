# Beta 80, part D: AniList tab, first-time setup, shelves (handoff)
Branch `beta80-anilist-setup` (made from `beta79-test`, newest merged in). Test branch in Mugiverse: `feature/beta80-anilist-setup-test`. Nothing released.
Owner Dec 28 23:40: YES to D1 (shelves, only the four sorted ones checked), D2 (AniList tab after Home, no sign-in), D3 (setup without screens 5 and 6).

## New files
- `ui/browse/frontpage/MugiAniList.kt`: AniList's rows (Trending now, All time popular, Popular manhwa, Top rated; novels have no manhwa row). One question for all rows, `MugiCatalogs.paced("anilist", 2_400)`, kept a day; if AniList refuses the big one it asks row by row. Last answer in `files/mugi_anilist_manga.json` / `_novels.json` (public lists, nothing about you, so not per profile). `isAdult:false` always. Its books are `Manga` objects with an id under -1000 and source `MugiAniList.ID`: never saved to the database.
- `ui/browse/MugiAniListPage.kt`: the tab, and the sheet after tapping a book (`MugiSourceFind.checkFlow`; same name = Found, else "Maybe: ...").
- `presentation/more/onboarding/MugiSetup.kt`: Welcome, Sources, Reading, Shelves. Modern only; Voyage keeps the old setup.
- `presentation/category/components/MugiAddToLibrarySheet.kt`: Add to Library as in setup-shelves (replaces `ModernAddToLibraryDialog`).
- Tests: `MugiAniListTest.kt`.

## Changed files
- `MugiReadHome.kt`: AniList's tab, its switch and rows in Edit Home. Saved in `mugi_home` (per profile): `anilist_tab` (on), `mix_on` (AniList rows you turned on; they start off).
- `MugiRowPlan.Kind`: `AL_*`. `MugiShelves.kt`, `MugiShelfScreen.kt`, `MugiShelfViews.kt`, `MugiBookFacts.kt`: a few lines each so AniList uses the same cards, rows and arrow page.
- `SmartCategories.findCategory`: web novels go to Web Novels, else Novels, else Light Novels.
- `MugiCoverShelf.kt` (the Library button of a book page), `MangaViewModel`, `HistoryViewModel`, `BrowseSourceViewModel`: in Modern a book Smart Categories is sure about no longer goes in silently; the sheet opens with that shelf checked (approved picture 3). The Add chip in Continue Reading and at the end of a chapter still save directly.
- `ui/more/OnboardingScreen.kt`: Modern opens `MugiSetup`.

## Differences from the pictures
- Welcome has "Pick a folder": the old setup asked for it, and downloads don't work without one. Four dashes instead of five, "Three quick steps".
- The sheet says how many sources don't have the book instead of a line for each; no chapter count (would ask every source again).
- Book details show story and genres in the sheet; characters are on AniList's page (a button opens it).
- AniList rows can be put on Home in "Together" only.

## For the test script
`past_read_setup` knows the new setup now (folder, then Skip). New flow `only=set80`.

## Results (Dec 29)
- Full unpublished build 52467137767: passed with all unit tests (per-profile guard too). Newest `beta79-test` (0fcec815) is merged in.
- Test phone `set80`: 32 of 33. The red one is the check itself (Library opens on the Manga shelf, Light Novels is behind the star; the book is saved, has its mark on AniList and opens from there). `src80` on the build before: 16 of 16.
- AniList answered the app with its real books, also to the one big question.
- NOT seen on a phone: a shelf picked by Smart Categories in the sheet (the made-up book has no type; only the rule is tested), installing from a store in the setup, Restore a backup from the setup, "didn't answer" and row-by-row, Fold and tablet, large text, TalkBack.
- "Add a store" still opens the older "Add sources" window (red filled choice).
