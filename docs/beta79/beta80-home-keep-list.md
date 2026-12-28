# Beta 80: Library Home. Nothing may be lost (owner, Dec 27)

Approved idea: Home replaces Browse in the island and comes first (Home, Library, Updates, Friends, Worlds). Top: search, "Home", ⋯.
Library side still opens on Library unless a setting says Home.

Check every line before the build:

Island: wheel + star, hold for Secret Library, tap Library again = wheel, Updates count, Friends, Worlds, lock/unlock row, kids profile hides Home, private red.
Discover: search all sources, Manga/Novels, recent searches (remove, clear all), Popular + Latest rows of pinned sources, your sources with status, Edit order (drag), All sources, Check again, source count line.
Sources (novel + manga): Add sources, global search, language/source filter, Custom Sources (novel), pin, + Pin, pinned order, hold menu, last used.
Extensions (novel + manga): search, Add extensions, updates count, filter, repos/stores, details, settings, install/update/uninstall/trust, open website.
Migrate (novel + manga): pick source, help guide.
Links that must still land: BrowseTab.showSources() (Quick sources x3), showExtension() (extension update notice), Browse tapped again = search.
Manga hidden setting: only novel pages.

Update Dec 27 13:45 (mockup /tmp/m/source-page-health-mockup.png, script /tmp/vb/src12.py; waiting for owner's yes):
- Sources are TABS inside Home: chips = Home (house icon, shrinks to just the house and stays pinned left when scrolled), then your sources. Extension update number on ⋯ and Extensions. No back arrow, island and ⋯ stay. On a source tab: island Home, phone back, or tapping the lit chip = mixed Home. Already on mixed Home: island Home = search.
- On a source tab: name + health line (tap = details, Check again, Open website), Popular/Latest/Filter equal size, banner, Just updated, Popular. Tap the chosen button again = back to the front.
- No "Continue here" anywhere outside Library. Problem = message with the right button; health dots on chips.
- Opened from elsewhere (Library quick sources, sources without a chip) = same page WITH back arrow.
- Home + source page go together in beta 79; reader after.
- ⋯ menu: 'Update all · 3' at the top when updates exist (same MugiExtensionUpdates.updateAll/queue, Stop/Try again). Keep Quick sources Update button, Alerts bell row (MugiExtUpdatesMenuItem, tap words = Extensions), notification.
- ⋯ menu top also has the APP update (EmbeddedHost.appUpdate/startAppUpdate/dismissAppUpdate): Update, Downloading %, Install, failed = Try again, ✕ hides it. Number on ⋯ = app update + extension updates. Mockup /tmp/m/home-updates-mockup.png (src14.py): SLIM menu, 226 wide, updates are plain cyan rows same height as the others; no second number on Extensions; retry row = "Retry 1 extension".
- Home must also run fenrirAutoCheckAppUpdate / Check again + pull down = fenrirCheckAppUpdate, like Library and Updates do.
- ⋯ menu last row = Settings (opens the same MoreTab page as Library ⋯ > 'More & settings'; MugiReadMore.open). Final menu script /tmp/vb/src15.py. Kids/private guard same as Library. Library's own ⋯ menu is NOT changed.

Update Dec 27 13:55 (owner's words; mockup /tmp/m/island-order-mockup.png, src16.py; waiting for yes):
- ISLAND = Home, Updates, LIBRARY (middle), Settings, | Worlds. (Replaces Home, Library, Updates, Friends, Worlds.)
- FRIENDS moves to the top on Home, source tabs, Library (Search, Surprise, Friends, Alerts, ⋮) AND Updates; same as Watch's top bar. Not in Private Library. MugiFriendsBar must get the new order too.
- SETTINGS is the island button (MoreTab: downloads, history, stats etc. all still there); removed from Home ⋯; Library ⋮ keeps "More & settings".
- Library keeps wheel, star, Private hold, second tap = wheel. Kids: no Home.

LIBRARY NEW LOOK (mockup /tmp/m/library-new-look-mockup.png, src17.py; waiting for yes):
- Top same as Home: search circle, centered "Library" (same word in Private, on purpose), Friends, ⋯ with number.
- Shelves (MugiFoldCategoryTabs: 3 equal at a time, count, "new", swipe, hold = collections, star = all shelves / hold star = sort) move to the TOP where Home has sources.
- Continue Reading = cover-colored cards (See all ›, swipe, remove, add/Not saved chip, history, resume all kept).
- Row above the books: All, New n, Rediscover, For You, ⋯ (Offline, Expected soon, Almost finished, Sources = quick sources with Update/All sources/Extensions, Show all).
- ⋯ menu: updates (replaces Alerts bell; "Extensions" list opens from the row text), Surprise, Filter & sort, Random book, Check new chapters, More options (Captain's Log, Reading Assistant, More & settings, imports etc.).
- Keep: banners (source down, checking, new source, backup), pull to refresh, slim bar "Webtoon 8" + sort when scrolled, wheel, selection bar, other Library looks (Bookshelf, Luxury) + Voyage untouched, "clear" cover header, wide/fold layout.
- UPDATES page gets the same top too (New / History / Calendar tabs).

SURPRISE IDEA (only an idea, mockup /tmp/m/surprise-mockup.png, src18.py; main repo VoyageScreens.kt SurpriseScreen; NOT for 79):
- Three wrapped gifts with hints (from: your shelf / like X / brand new; genre; length). Tap = opens. Read chapter 1, + Library, Open the others, Not for me, Three more. Filters: Type, Length, Where from.
- Today in Read "Discover" only offers unread SHELF books (books.filter readCount==0): needs real new books from sources.
- Private books never offered; reading privacy lock stays; Voyage style keeps the treasure chest; reduce motion = no animation.
- Watch: MugiAppStyle.modern gets the same with purple; keep kinds (Movies, TV, Anime, K/C/J) + minutes filter.
- "Random book" stays (opens one at once) unless owner wants it merged.
- Surprise PLACEMENT (src19.py): a "Surprise me" card on Home between Trending and the first source row (can be moved/turned off in Choose rows); also stays in Library ⋯. Gifts bigger and centred, buttons low by the thumb.
- Surprise LOOK v2 (src21.py) replaces the striped gifts and the gradient card: a normal Home row "Surprise me ›" with three real covers BLURRED (genre under each); tap = cover clears, book page; › = pick page with Type/Length/Where from on the page + Three more. Watch: Type All/Movies/TV/Anime/Drama (keep K/C/J), Time, Where from. Waiting for owner's reaction.

MANGA / NOVELS SWITCH (mockup /tmp/m/manga-novels-switch-mockup.png, src22.py; waiting for yes):
- Two-part switch in the MIDDLE of Home's top bar, replaces the word "Home" and the extra row. Swiping an empty part of the page/changing side switches too (not over rows that scroll sideways). Source chips, rows, Surprise, Choose rows and search all follow it. Remember last side (MugiRecentSources.novels).
- On a source: name + status there instead. hideMangaUi (novels only) = word "Home", no switch.
- SWITCH v2 (src24.py, /tmp/m/home-small-switch-mockup.png; waiting for yes): ONE button "Manga ⇄" / "Novels ⇄" in the middle, tap flips. FRIENDS STAYS on top on Home, source tabs, Library, Updates (owner: likes where it is; do NOT move it into ⋯). Search keeps typed words when flipped. Same button on Sources, Extensions, Migrate. Screen reader: "Showing manga, switch to novels".
- TOP BAR v3 (src25.py, /tmp/m/home-calm-top-mockup.png; waiting for yes): switch = plain title text "Manga ⇄" (no box, cyan arrows, 48dp tap area); Friends + ⋯ share ONE rounded capsule, number on its corner; same on Home, source, Library, Updates. Private Library: capsule has only ⋯.
- IMPROVED (src26.py, /tmp/m/home-improved-mockup.png; waiting for yes): source page = Popular/Latest/Filter row UNDER the banner (picture clear); status line only "● Online ⌄" (time etc. in the details; a problem status always shows its full name). Scrolling down: top bar slides away, only the source chips stay (house + sources), on Popular/Latest also the 3 buttons; a small scroll up brings the full top back. Library: same, slim bar "Webtoon 8" + sort stays as today. Return-to-top button kept above the island.

UPDATES PAGE (src27.py, /tmp/m/updates-new-look-mockup.png; waiting for yes):
- Same top: left circle = the page's main action (New: check now; History: search; Calendar: category filter), "Updates" + short line, Friends + ⋯ capsule. Tabs New n / History / Calendar as equal pills. Kind chips All/Manga/Novel/Manhwa/Manhua under them (setting showFilterChips kept).
- Cards stay the Dec 24 ones (glow card, open to chapters, dim when read, download, hold = select + bottom bar, play on History, reminder bell on Calendar).
- ⋯: updates on top; New = Filter (lit when active), One card per book / Show day by day; History = Show as grid/list, Show last chapter only, Clear history; Calendar = nothing extra. Reading time ("3h 20m") moves to the first line of History's list.
- Calendar: Month/Week, All/My Library kept. Pull down also checks for an app update.

SETTINGS PAGE (src28.py, /tmp/m/settings-new-look-mockup.png; waiting for yes). File: presentation/more/MugiReadSettings.kt (Modern only; Voyage look unchanged).
- Top: search (settings search) / "Settings" / Friends + ⋯ (updates, Help, About).
- Captain's Log card with real streak + this week (stats hidden when reading privacy is locked or private books only; no streak = plain card). Tap = Log.
- 3 equal tiles: Downloaded only, Incognito, Smart Categories (tap flips).
- Settings: Library & Reader, Privacy & Security, Sources & Tracking, Notifications, Data & App. Your books: Reading Atlas, Organize My Library, Smart sorter, Downloads (= old Offline shortcut). Footer with version + credits kept.
- MOVED one level down: Read privacy shortcut -> Privacy & Security (already there); App style card -> Library & Reader > Look; Classic Atlas -> Library & Reader > Library.
- Group pages keep every row: LibraryReader 6 (+2), Privacy 2, SourcesTracking 4 incl. "Translation and more", DataApp 9 incl. All app settings, Advanced, Storage cleanup, Help, About.
- "Manga & novel sources" row opened Browse > Extensions: must open the new Extensions page.

ONLY LOOK (owner Dec 27): the new Library is the only look in Modern. Remove "Library look" row (EmbeddedModeSwitch ~618) and picker from Modern; Modern already uses Look.Regular (effective()), so nothing visible is lost. Voyage code stays untouched/locked.

CLOSED LIBRARY / COVER (src29.py, /tmp/m/closed-library-mockup.png; waiting for yes). Files: presentation/vault/MugiLibraryCover.kt, Vault.kt (libraryDoor OFF/COVER/LOCK, LibraryCoverRule 60 s, never mid-chapter), ClearWaterReadBar(cover=true).
- Cover art + light ring stay. Top: search/gift/bell removed; only ⋯ and only when there is an update (updates menu only).
- Cover's island: Home | Open Library (middle, wide) | Worlds. Opening lands in Library and the island grows to its 5 buttons.
- NEW: Home can be used while closed. While closed: no In Library badges, no shelf picks in Surprise ("On your shelf"), no Updates/Settings buttons, no new-chapter count, For You/history-based reasons hidden; Settings + Library reached only after opening. A book page opened from Home: hide saved/progress state? -> show it normally only after opening.
- LOCK (PIN/fingerprint) = whole Read side stays locked, Home too. Private Library unaffected.
- Any deep link (notification for a chapter, Continue widget) opens the cover first like today.
- COVER v2 (src30.py): owner said the blue sky no longer matches. Book art kept (slightly calmer), sky replaced by A = navy + teal/violet glow like the island (recommended), or B = own shelf very blurred. Same top bar (Library, Friends + ⋯), normal island colours: Home | Open Library | Worlds. Text "Your library is closed / Tap the book to open it". Waiting: A or B, and Home usable while closed (yes/no).
- COVER v3 (src31.py, /tmp/m/closed-library-simple-mockup.png): owner picked B (own shelf blurred) but WITHOUT the glowing book. 3 choices for the middle: 1 round button, 2 plain book, 3 three hidden covers (recommended: 1). Opening = the blur clears (replaces the ring), island grows to 5 buttons. Blur must be done so no title/face can be read (draw tiny, then scale; Android < 12: plain navy glow). Private Library books never used in the blurred shelf.
- COVER v4 (src32.py, /tmp/m/closed-library-shelf-mockup.png; "Again" = new ideas): 1 full quiet bookshelf with plain spines (recommended; drawn in code, no titles, not the user's own books, works on every Android), 2 one row of books on blurred shelf, 3 only words on blurred shelf. No second Open button (island has it); tap anywhere opens. Opening 1 = bookshelf slides up / fades to the real shelf.
- COVER FINAL: owner picked 3 = words only on own blurred shelf ('Welcome back / Tap anywhere to open your library'), opening = blur clears. Old Android: navy glow.

BOOK PAGE (src33.py, /tmp/m/book-page-new-look-mockup.png; waiting for yes). Files: manga/MugiModernBook.kt, MangaScreen.kt (small + large layouts), FenrirBookPage.kt, MugiBookSources.kt, components/MangaToolbar.kt.
- Uses the cover tint already built in 79 (page, tabs, bar, buttons follow the cover; private books stay red; setting to turn off).
- Top: back circle | capsule download + ⋯. Centered cover (tap = big cover), title, type · status · chapters, author (tap = search), "In library" / "+ Library" pill once (hold = shelves), progress line.
- "Reading source" card -> one line "● Weeb Central  Auto, 1 backup ›"; tap = sheet Read from: Auto / main / backups with health dots, last read from, + Add backup, Manage sources. "isn't answering / Add as backup / Not now" offer still shows on the page itself. Other versions (MugiOtherVersions) kept under it.
- 4 equal tiles: next update, tracker, website (hold = long action), Friends. Novels: Search tile goes to ⋯ Find chapter.
- Summary + Read more, notes, genres (tap search, hold copy). Then tabs Story/Chapters/Preview/Reviews (stick on top when scrolling), chapter row filter + order. You may like, reviews card, skipped/missing chapters, translate state all stay.
- Bottom bar: page bookmarks | Continue/Start/Read again/Read Ch. n | ⋯ reading options (latest, incognito, from chapter 1, download next 5, order) unchanged; selection bar unchanged.
- ⋯ sheet: equal tiles Share, Notes, Edit, Shelves, Refresh, Translate (+ downloaded), Find chapter, Export EPUB + rows Migrate, Similar, Duplicates, Word count, Private Library, Clear custom info, scroll to top/next unread/bottom. Show only what fits the book (EPUB/word count = novels).
- BOOK PAGE v2 (src34.py, /tmp/m/book-page-big-picture-mockup.png; waiting for yes; replaces src33 layout): big cover on top like the source banner (small/low-res cover = whole cover on a blurred copy, same rule as MugiSourceHome Banner), type+status, title, author, progress, one row: Continue/Start | ✓ or + (library; hold = shelves) | page bookmarks | ⋯ reading options. Then summary, genres as plain colored words (tap search, hold copy), 4 plain items without boxes: source (dot = health, tap = Read from sheet, which also gets "Open website"), next update, tracker, Friends. Tabs + chapters. Bottom bar only slides up once the Continue row has scrolled off. Private = red. Sheets from src33 (Read from, ⋯) unchanged.
- BOOK SOURCE SWITCH (src35.py, /tmp/m/book-source-switch-mockup.png; APPROVED Dec 27 15:31): one-tap chips directly under the tabs on Chapters: Auto, main, each backup (scrolls sideways when many), + (Add backup / Manage sources; hold a chip = its options). Dot = health; the source Auto is using has a soft outline. Tap = switches at once, small message "Reading from Comix. Your place is kept." Down = red dot + one line saying what Auto uses. Stays on top when scrolling. No backups: only main + "+". Website is back as the 4th plain item. Tabs = plain words with underline again.

PRIVATE LIBRARY (src36.py, /tmp/m/private-library-mockup.png; APPROVED Dec 27 15:41). Same pages as normal in red; title stays just "Library".
- Way in unchanged: hold Library in the island ~0.48 s (Silent Reveal / Hold the compass settings), a ring fills while holding (only if the setting is on). Hold again = hides.
- PIN page: calm pad on blurred page, says only "Enter your PIN", fingerprint key = use the phone's check. Phone fingerprint/face and the chosen Reveal animation (hologram, vault doors...) stay as options.
- NEW: red lock in the top capsule where Friends is = close at once, on every page while open. Friends hidden while open.
- While open Home/Updates/Settings/book pages are red too. Saving a book goes to the Private Library (already true: mugiKeepPrivateIfSecret); say it once with a small message. Normal shelves' data never shown in red view and the other way round; no trackers auto-linked.
- Keep: screenshots blocked (Allow screen recording), auto-lock, hide notifications, LOCK mode, move in/out from book ⋯ and selection bar, private categories, collector's books.
- Closed cover ("Welcome back") + reveal: closing the app closes private first.

COLOR (src37.py, /tmp/m/library-colors-mockup.png): owner says the cyan/navy blue doesn't look good. Choices sent: A soft blue 9CC2FF on 10141f, B charcoal + white, C sage 9AD9BE, D warm gold F0C78A. My pick: A or B (see chat). Applies to the whole Library side (MugiScreenColors.Accent, MugiIslandLook, MugiSlimBar etc. = every 0xFF19F4FF there, ~grep), Private stays red, Watch purple, book pages follow the cover.
- E BLACK AND RED (src38.py, /tmp/m/black-and-red-mockup.png; owner's own idea; waiting for yes): bg 0A0A0B, surfaces 19191b, lit chip 3b1216, accent FF4D55, small words on colored cards FFB3B6, island 2b1114 -> 171718. PRIVATE LIBRARY then becomes GOLD (F0C78A on 12100c), private book pages gold too. Health "down" dot stays red but always with words; delete/errors use a different look (icon + word). Closed cover, PIN etc. follow.
- F BLACK + WHITE, LITTLE RED (src39.py, /tmp/m/black-little-red-mockup.png; owner: "don't do everything red"; waiting for yes; replaces E): bg 0A0A0B, surfaces 19191b, island 242427->17171a, the picked button = white F2F3F5 with dark text, small labels gray 9b9ea6, "n new" bold white. Red FF4D55 ONLY: number badges + the line under the current island button (+ progress? no, white). Private Library can stay fully RED as approved (src36) because the normal side is no longer red.
- G (src40.py, /tmp/m/black-red-outline-mockup.png; owner's request, waiting for yes; replaces F's white picked button): picked button = red outline 1.5dp FF4D55 + red word/icon FF5C63, NO fill. Rest as F: numbers red, island line red, everything else black/white/gray. Continue/Read buttons stay white.
- G APPROVED Dec 27 16:34 (with dark behind chips on pictures). G detail: over a PICTURE (source banner, book cover) every chip, picked or not, gets 0A0A0B at ~72% behind it + the picture's top fade stays; on plain black the picked chip has no fill. (src41.py, /tmp/m/source-button-closeup.png)

LAST DRAWINGS (Dec 27 16:40; waiting for yes)
- src42 /tmp/m/sources-and-search-mockup.png: Sources / Extensions n / Migrate = 3 pills on one page (⋯ rows open the right one), title + small "Manga ⇄", back arrow, + and ⋯. Sources: Pinned (Edit order), by language, status words + seconds, pin; hold menu, + Pin, Custom Sources, filter, check again in ⋯. Extensions: search, updates + Update all + progress, Installed (gear), Ready to add, repos/filter/make your own in ⋯, untrusted/obsolete states. Migrate: tip, sources with book count, broken first, help. Search results: chips All/Pinned/Manga⇄/Has results, row per source with count, "✓ Saved" white, problem line, "search sources you haven't installed", paused sources line.
- src43 /tmp/m/book-tabs-and-tracker-mockup.png: Story (recap, characters, Watch it, Story Memory), Preview (chapter picker, pages; novels = opening lines), Reviews (score, sites chips, other title search), Tracking sheet (tiles; Add; ⋯ = remove, open site, private). Page fades to BLACK 0A0A0B, not navy.
- src44 + rd8c /tmp/m/downloads-and-reader-mockup.png: Downloads Queue (now, next drag, failed Retry, pause) + Offline (size, Clean up = storage screen); reader in black/white: bar fill white, picked settings = red outline + word, switches white. All reader options kept.
- Rule everywhere: picked = outline + word, no fill (red on black pages, cover color on book pages, red in Private).
- Rest gets the look without a drawing: Atlas, Organize, Smart sorter, custom sources, repos, import, every Settings page, selection bar, loading/empty/error, tablets/foldables, dialogs and sheets.
- ⋯ menus/sheets: dark gray 1d1e21, no navy; update rows white with a red icon. Way there: Home ⋯ > Sources (src45.py, /tmp/m/where-sources-is-mockup.png). Sources ⋯: Check all again, Languages, Pin order, Custom sources, Install from a link.
- READING OPTIONS sheet (src46.py, /tmp/m/reading-options-mockup.png; waiting for yes; file FenrirBookPage.kt MugiReadingOptionsSheet): fits without scrolling. Two big tiles Continue/Read again (cover color outline; keeps page number + time) and Latest; equal tiles Incognito, From Ch. 1, Next 5 (only when there is something to download); Chapter order = two buttons for THIS book + switch "Use for all books". Private = red.
- LESSON: owner found this pop-up missing. Before building, go through every *Sheet/*Dialog in the list and give each the same look.
- CHAPTERS (src47.py, /tmp/m/chapters-mockup.png; waiting for yes). Row: dot = unread, name, date + "from Comix" (backup source) + translation group + translated mark + versions count, bookmark, small progress; read = dim; the chapter you're on = outline + page + line; right = download / ring / white check (downloaded) / error. Swipe actions kept. Missing chapters = dashed line + Find (FenrirSkippedChip "Mark read" stays). Hold = pick: ✕, count, All (invert in More), bar Read / Mark / Get / Delete / More (unread, previous as read, range, translate, EPUB, copy links, remove). Filter sheet: Unread/Downloaded/Bookmarked Only|Hide, Sort Number/Date/Source/A-Z, Show Name/Number/Both, Translation group, Use for all books, Reset. Reader's list: search, order, same rows in red/black, opens at your chapter.
- Picked chips on the book page: outline only too (Auto etc.).
- BOOK PAGE COLOR v3 (src48.py, /tmp/m/book-page-black-mockup.png; owner asked "why is the background green?"; waiting for yes): page is BLACK 0A0A0B like the others; the cover picture on top fades to black; only the accent (Continue, picked outline/word, dots, progress, links, icons) uses the cover's color. All tabs, sheets, chapter list and bottom bar on black/dark gray. Private = same with red accent (and its dark red background as approved). Change the 79 code: MugiBook.tint only drives the accent, not the background (mugiBookGlow/background off).
- BOOK PAGE COLOR v4 (src49.py, /tmp/m/book-page-like-paperback-mockup.png; B APPROVED Dec 27 17:08). Paperback: faint dark cover tint behind top + summary, near-black chapters, its buttons ALWAYS red. A = black + cover-color accents. B (recommended) = faint tint on top fading to black at the chapters, accents = the same red as the whole app, Continue white. With B: everything in the plan that says "cover color outline" on book pages/sheets becomes red; MugiCoverTint only drives the faint background.

ALL WORLDS: APPROVED "Black family" Dec 27 17:13, its own beta after the Library side. (owner asked: does a different color per world feel disconnected? src50.py, /tmp/m/worlds-one-family-mockup.png; waiting for answer). My advice: yes when the whole page is colored; no when only the accent is. One family = same black 0A0A0B, same top bar, same dark gray island, white main button, picked = outline + word; each world keeps ONE accent: Read red FF4D55, Watch purple C9A2FF, MugiTube orange FF9A6B, Shorts rose FF9DB4. Main repo: mugiAmethystPage (MugiVerseDesign.kt), MugiFoldDock, MugiWorldBar, ShortsColors.Page/Panel, TubeColors (already black). NOTE: beta 78 (unreleased) makes Watch MORE purple (owner asked "Purple"); tell the owner; not to be changed without a yes. Watch layout itself was not redesigned.

LIBRARY TOOLS (src51.py, /tmp/m/library-tools-mockup.png; waiting for yes)
- One sheet, 4 tabs: Filter (Only/Hide rows: downloaded, unread, started, bookmarked, finished, tracked per tracker, custom interval; Sources; missing source; Clear all, Show n books), Sort (Last read, New chapters, Date added, Title, Unread, Most chapters, Your score, Last checked, Source, Random, chapters fetched, group by type; direction words fit the sort; Only this shelf), View (covers/list/columns/badges/tabs/titles, search options), Tags (include/exclude, AND/OR, search). KEEP every option of LibrarySettingsDialog + MugiSortSheet incl. genre, country, novel kinds.
- Star = Shelves: find, cover stacks, count, new badge, pinned first, Edit, + New shelf (= categories dialog), hold star = sort.
- Hold book: ✕, n picked, All (invert in More), red outline + check; bar Move/Read/Download/Delete/More (unread, private/make public, migrate, translate, EPUB, copy links, update selected).

QUICK PRIVATE (src52.py, /tmp/m/quick-private-mockup.png; owner's question Dec 27: "too lazy to switch, can I read without it showing on the regular side?"; waiting for yes)
- Hold Library -> PIN/fingerprint (as set) -> small dark red sheet "Just for you": last 3 private books + "Open the whole Private Library". Tap a book = reader opens for THAT book only; the regular side never switches. Close the reader = back where you were, locked again.
- Needs a per-book pass: today ReaderActivity blocks Vault.isHidden(mangaId) and unlock() opens everything + setSecretView(true) (Vault.kt ~344). New: Vault.allowOnce(mangaId) valid only for that reader session, cleared on close / leaving the app / screen off; reader SecureWindow on; no recents preview; notifications/widget/trackers/Continue/History/Updates stay clean (existing hiddenIds rules since the vault stays locked); progress saved to the private book as usual.
- With no private books in progress: goes straight to the Private Library. If "Lock private books" is off: no PIN, sheet opens after the hold.
- One-off reading of a normal book without history = existing "Incognito".

SAVE PRIVATELY (src53.py, /tmp/m/save-privately-mockup.png; owner confirmed Dec 27 18:43 this is what they meant; design waiting for yes)
- On a book page on the REGULAR side: hold + -> Add to Library / Save privately / Pick a shelf. Save privately = private flag FIRST (Vault.addNow), then favorite, so it never flashes in the regular Library. Page stays open, + turns into a lock, message "Saved privately. You can keep reading here."
- Reading works without PIN and without switching while this book page stays open: per-book pass (same Vault.allowOnce as Quick private); ends when leaving the book page / app / screen off. Then the reader's isHidden block is back.
- Works for an already saved book too (hold the check -> Move to private) and for one already being read: its old history, Continue card, updates, notifications, tracker auto-link, recents, widget, downloads list must disappear from the regular side.
- Later from the regular side the book looks never saved (mugiShownFavorite already does this; also hide progress + read marks).
- "Save privately" only appears when the Private Library is set up; setting to hide it. SecureWindow on while the pass is active.
- Quick private pop-up (src52) = optional companion for coming back later; owner has NOT approved it.

=== BUILD PROGRESS (beta 79 code, /home/claude/beta79/library; backup before this: beta79/backup/library-before-new-look.tgz). Owner said yes Dec 27 18:44 to private saving + pop-up + start building. Nothing pushed. ===
DONE: private saving (BookPass.kt, Vault.pass/openOne/verify, MugiOnePrivateBook.kt, MugiCoverShelf menu + MugiBookLibraryButton (ready for the new Continue row, not placed yet)), quick private sheet (MugiQuickPrivate.kt), tests BookPassTest (4 pass); colors everywhere (MugiPick.kt: mugiPick/mugiPickText/mugiMain/switches); island order; MugiTopBar.kt on Library, Updates, History, Calendar, Settings; Home (MugiReadHome.kt) + source as a tab (BrowseSourceScreen.Embedded) + MugiSourcesScreen page; "Continue here" removed; Choose rows sheet; SHOW_MORE action. main repo: beta79/main-changes/FriendsWiring.kt must replace the original together with this.
NOT DONE: Library page body (shelves on top, All/New/Rediscover row), Settings tiles + moved rows, book page (big cover, Continue row, source chips, tint only as faint background), Private red pages + PIN page, closed Library "Welcome back", remove "Library look" (Modern), source page tab for sources opened from elsewhere uses the old bar with back, every remaining sheet/dialog, tablets, Surprise.
NOT COMPILED: only grammar + imports checked. Needs a GitHub build.

TEST BUILD PASSED Dec 27 evening: run 52193392698 (publish off), branches feature/beta79-test (Mugiverse) + beta79-test (tsundoku1.0.0). Again: /home/claude/beta79/testbuild.sh "words" then waitbuild.sh. The beta 78 main code had 2 build errors (HomeScreen styleOn, FenrirHomeParts import); fixed in /home/claude/mugiverse.

SCREENSHOTS: flow new79 in mugi_screens.py; third run started Dec 27 ~20:20 ET; pictures land on branch mugi-screens-beta79-test-new79 (phone/n*.png, feature_results.txt). First two runs never reached the Library (script).

FIRST REAL SCREENS (Dec 27, run 52205834763): Library, Home, source tab, Updates, History, Calendar, Settings all open, no crash. To fix: "Modern" word invisible in Settings > App style; tabs/pills were filled (fixed in code, not built); calendar's today is a filled circle; "in Browse" text -> Home; "Nuvio will store" -> MugiVerse; "+ Add to library" cut off on the book page (goes with the new book page). NOT TESTED YET: private saving + pop-up (the tour tapped nothing: the book page's library button has no name "Collections" in the dump), Home menu rows (tour was on search).

## Progress, Dec 28 (morning)
- DONE in code: Updates/History/Calendar are Home's chips; calendar's day is outlined; book page (MugiBookTop.kt, MugiSourceRow in MugiBookSources.kt, see-through top bar, white Continue, plain genres/actions, tabs in red word). Main script flow `new79_checks` uses the "Library" button on the book page.
- NEXT: check the test build + screenshots (private saving in the tour), then Library page body, closed Library page, red Private Library + PIN, rest of Settings, leftover sheets, tablets.
- Dec 28 12:20 UTC: build 52287441805 passed (not published), screenshots on mugi-screens-beta79-test-new79. Book page, source chips, Updates chips, History, Calendar OK. Private: "Save privately" stays on the page, reading works without unlocking, and it stays out of Library and History.
- NOT CONFIRMED: holding Library ("Just for you" sheet) showed nothing in the tour. The test phone has no screen lock and no MugiVerse PIN, so the check may refuse silently. Look at MugiReveal.request (MugiSilentReveal.kt ~132-175); set a PIN in the tour first. If there is no lock at all, tell the person instead of doing nothing.
- Home menu rows (Choose rows, Sources, Extensions, Migrate) are there (n04_home_more); the tour script now opens them properly, not run yet.
- Dec 28 14:15 UTC: build 52305074091 passed (not published). DONE and seen on the phone emulator: Library page body (MugiLibraryTop.kt: MugiBookFilters + MugiContinueCards; shelves on top as chips), closed Library "Welcome back" (MugiLibraryCover.kt), source chips with a backup, holding the Library BUTTON (before, only the wheel took the hold) -> phone check -> "Just for you". Failed checks now say why (MugiReveal.say). "Library look" hidden in Modern.
- Built, NOT seen yet: calm PIN pad (CalmPinPad in MugiSilentReveal.kt; needs a MugiVerse PIN set in the tour).
- The tour's four "is in Home's menu" checks fail in the script; the rows themselves show in n04_home_more.
- NEXT: red Private Library pages, rest of Settings, leftover pop-ups, tablets (look at tablet/ and fold_inner/ pictures first).
- Dec 28 16:10 UTC: build 52322911425 passed (not published), seen on phone, fold cover, fold inner, tablet. DONE: Settings (MugiSettingsHome.kt: Log card, 3 tiles, Settings / Your books, group pages in parts; test MugiReadingWeekTest), PIN page (MugiPinPage), red Private pages (MugiIslandLook.Chip, lock in the top capsule, white Continue), ring while holding Library, "Saved to your Private Library" said once, tablet book page + closed Library fixes.
- Tour note: on the phone "a book with a backup shows Auto" can miss when the "Checking books" banner moves the page; it passed in build 52305074091 and on the other three screens.
- NEXT: leftover pop-ups and sheets (Filter & sort sheet, dialogs, settings pages inside), then ask for the release yes.
- Dec 28 18:26 UTC: READY FOR BETA 79, waiting for the owner's yes. Pop-ups, shelves, sort, picking, settings pages, no more App style (Voyage on hold for good, Dec 28). All 17 checks pass on phone, fold cover, fold inner, tablet; 36 of 37 pop-up checks (the last one is a missed tap in the script: chapter picking and the chapter filter were not seen).
- Full build with tests passed: 52345064723. Later small changes built with quick=true (no tests); the release build runs all tests again.
- FASTER: QUICK=true ./testbuild.sh "words" (no tests, reuses work), ./shots.sh pop79 (phone only), ./waitshots.sh. Final look: ./shots.sh new79 '["phone","fold_cover","fold_inner","tablet"]'.
- Release steps after the yes: Library beta79-test -> friends-reading; main feature/beta79-test (with FriendsWiring.kt) -> feature/atlas-4; new line in .github/beta-request.txt starts the beta build.
