# HANDOFF: MugiVerse beta 80 (reading side) - written Dec 28 2026, ~20:10 ET
Read this first, then `beta80-home-keep-list.md` (every decision with its time; search for OWNER). In the Library repo both are in `docs/beta79/`, mockups in `docs/beta80/mockups/`.

## The owner
Phone user (Claude Android app, New York). Short, simple replies. Mockup before new designs. NO build without a clear yes; NO release without another clear yes. Watch their usage and time. Look: background 0A0A0B, picked = red outline FF5C63 + red word (never filled red), main button white. Never mention "hold Library" (Private Library) in tips. Don't lose features.

## What the owner said yes to (Dec 28, 20:06 ET)
Save everything on the GitHub test branch and build the LOCK and SPEED fixes as an UNRELEASED test. NOT a release.

## Where the code is
- Library: repo `fenrirfen-cell/tsundoku1.0.0`, branch `beta79-test`. Main app: `fenrirfen-cell/Mugiverse`, branch `feature/beta79-test` (submodule `tsundoku`).
- RELEASE branches, don't push without a clear release yes: `friends-reading` (Library), `feature/atlas-4` (main). Beta 79 = r965, tag fenrir-1.1.0-beta.3-r965, on the beta updater only.
- Test build, never published: workflow `fenrir-build.yml` on `feature/beta79-test`, inputs force=true beta=true publish=false quick=true (~14 min). Pictures: `mugi-screens.yml` with run_id of that build, only=pop79 or new79.
- Release recipe (after a yes): Library commit -> `friends-reading`; main commit with the new submodule pointer + a new line in `.github/beta-request.txt` -> `feature/atlas-4`; `whats-new.md` max 4 points.

## Done in code (never run on a phone; see "Status" at the end for the compile)
1. Speed: FirstPages.kt, SourcePagingSource.kt, BrowseSourceViewModel.kt, MugiDiscoverBooks.kt, MugiSourceHealth.kt, FenrirRecs.kt, JsSource.kt, JsPluginManager.kt.
2. Lock: names no longer in notifications/spoken alerts/morning summary/reminders while locked (LibraryUpdateNotifier, MugiQuietHours, UpcomingReminders); phone widget obeys the lock and Private Library (WidgetPrivacy.kt, App.kt); wrong PIN tries survive closing the app (PinRule.kt, Vault.kt).
3. Not used by any screen yet: KeepClosed.kt (rules + tests); `ui/browse/frontpage/`: MugiFrontRows (reads a site's front page), MugiRowPlan (names, looks, Home mix), MugiBookAddress (how a source saves books), MugiFrontLoad (loader). Tests: MugiFrontRowsTest, MugiBookAddressTest, KeepClosedTest, FirstPagesTest.

## Next, in this order (split into small betas)
A. First beta: 1 + 2 + tabs (34 dp, hold and drag, the owner's order wins over pins; move-tabs) + Welcome back only on Library with the real island usable (draw it in HomeScreen's Library tab, not in MainActivity) + Keep closed with One tap / PIN (keep-closed-with-pin; also Downloads, statistics, duplicates, sorting, tracking, recent searches; lock settings ask for the PIN; first PIN must not need a phone screen lock; a way back for a forgotten PIN when the phone has no screen lock). Reading side always opens on Library.
B. Source pages (tap-an-extension, rows-everywhere), front-page rows, new Home (home-mixed; existing users keep theirs until they pick Together).
C. Extensions: another Claude may be doing this on branch `beta80-extensions`; its page is `docs/beta80/EXTENSIONS.md`.
D. AniList tab, first-time setup (setup-shelves). home-edit-rows, anilist-tab, setup-and-extensions: shown, no clear yes.

## One page per part (give a Claude ONE of these; different parts, different branches)
- A: `docs/beta80/PART-A-LOCK-AND-TABS.md` (the first Claude is on this) - B: `PART-B-SOURCES-AND-HOME.md` (after A) - C: `EXTENSIONS.md` (can go at the same time) - D: `PART-D-ANILIST-AND-SETUP.md` (last)

## To test on a device
Opening a novel plugin from Home, a site without pages (list must end), filter panel right after opening, default filter preset, Slow label, new chapter notification with the lock on, the Updates widget with lock/Private Library, 5 wrong PINs then closing the app.

## Trying the pure parts without a build
kotlinc + jsoup 1.23.1 built from its GitHub source (plus google/re2j and empty org.jspecify annotations): see `docs/beta80/row-checker/tools`.

## Status (Dec 28 2026, 20:40 ET)
- Unreleased quick test build 52422530112 on `feature/beta79-test`: PASSED (compiles; quick builds skip the unit tests). App file: artifact MugiVerse-apk of that run.
- Extensions: the other Claude's work is on `beta80-extensions` (compile not tested yet); doesn't clash with this branch.
- Emulator run of that build (new79, phone): app opens, all 17 checks PASS, Home/source/closed Library/PIN page look the same as beta 79. The two or three blank covers on Home are in beta 79 too (test books without a cover until opened).
- NOT tested yet: notifications and the widget with the lock on, wrong PINs then closing the app, real online sources (speed), the unit tests (a full build runs them).
- Part A written (tabs, Welcome back only on Library, Keep closed): build 52432273136 PASSED. Checks: MUGI_ONLY=new80 in mugi_screens.py (`./shots.sh new80`). Not tried on the test phone: dragging tabs (needs 2+ sources), notifications, widget.
- OWNER Dec 28 21:06: "Let's release everything together": NO small beta for the lock fixes. All parts (A lock/tabs, B sources/Home, C Extensions, D AniList/setup) go out as ONE beta 80. Order of joining: A, then C, then B, then D; full build + device test after each.
- OWNER Dec 28 21:07: YES to the first Claude writing parts A and B and running UNRELEASED test builds whenever needed, without asking each time. Release still needs its own yes. The other Claude: C, then D (pictures first).

## Status (Dec 28 2026, 23:25 ET)
- PART A DONE and pushed: build 52432273136 (quick) passed; test phone run `new80`: 24 of 24 checks PASS (closed Library/Updates/History/Calendar, bar usable, Home open, other pages about you closed, one tap opens all, sheet, PIN keys, wrong PINs wait also after closing the app, turning off asks for the PIN, beta 79's setting comes along).
- Part A leftovers: the zoom wheel still shows in the bar on a closed Library (hide it); closed Updates has no ⋯ (the picture had one); dragging tabs, notifications and the phone widget not tried on a device (the test phone has one source); unit tests run only in a full build (quick=false).
- Other Claude's Extensions screens must implement `eu.kanade.presentation.util.OpenWhileClosed`, or they close together with the Library.
- PART B: nothing on screen yet. Start in `presentation/browse/MugiSourceHome.kt` (called from `BrowseSourceScreen.kt` with `showHome`; popular = first page of the pager, latest = viewModel.homeLatest) and add `MugiFrontLoad.rows(source)` + `MugiRowPlan.page(...)`; the three buttons (Popular, Latest, Filter) go away on the front: Filter into the menu on top. Then the page behind the arrow, then Home in `MugiReadHome.kt` HomeFront.

## Status (Dec 29 2026, 00:45 ET)
- PART B is on screen and works on the test phone (flow `src80`, made-up sites): mixed Home, source rows, arrow page, by day, more pages, Filter in the menu, last time's books without internet. Fixed after the first look: cards that stayed gray, cards without a story, long times ("1 hours ago" -> "1h"), and the size wheel no longer shows (or shows books) while the Library is closed.
- PART C (Extensions, 864ddbb) is JOINED into `beta79-test`; its pages are marked OpenWhileClosed, `mugi_ext_off` is per profile. The other Claude's test flow `ext80` is in the same script now. From here on work on `beta79-test`; `beta80-extensions` is finished unless something new comes.
- Next: full build with unit tests, flows src80 + ext80 + new80 + new79 on that build, then part D (AniList tab, first-time setup: pictures to the owner first), then `whats-new.md`, then ask for the release.
- PART D is offered to the OTHER Claude (branch `beta80-anilist-setup`, from the newest `beta79-test`), waiting for the owner's OK on D1-D3. The Claude who did A and B doesn't touch it: only testing, fixes, joining, what's new.

## Status (Dec 29 2026, ~00:40 ET)
- Full build 52449357899 (A+B+C, unit tests) passed. Test phone on it: new80 24/24, ext80 33 (the 4 "missed" slides were the test's mistake: sliding an open card back closes it), src80 15, new79 17 (old test looked for "Choose rows", now "Edit Home").
- Found by src80 and fixed: a novel plugin that starts up slowly gave an empty list once, and then the site's own rows stayed away for up to 2 hours. Now the list is asked again and the page tries again after 20 s.

## Status (Dec 29 2026, ~01:10 ET)
- Library `beta79-test` be673cd, full build 52455551117 with unit tests: PASSED. Test phone on that build: src80 16/16, ext80 34/34, new80 24/24, new79 17/17 = 91 of 91.
- Part D is being built by the other Claude on `beta80-anilist-setup`. When it's ready: merge into `beta79-test`, full build, the four flows + its own `set80`, `whats-new.md` (max 4 points), then ask the owner for the release.
- Never tried on a device: real manga extensions and real sites, Fold/tablet, notifications and the widget with a lock.

## Status (Dec 29 2026, ~05:30 ET)
- PART D JOINED (9d02e2f) into `beta79-test`. Build 52490531303 (full, unit tests) passed. Test phone: src80 16 + ext80 34 + new80 24 + new79 17 all pass, set80 32/33 (test's mistake), Fold inside screen: src80 15/16 (test's mistake), set80 32/33.
- Found while looking at the pictures, fixed after that build: covers of novel plugins, picture servers and AniList loaded one by one (MangaCoverFetcher only skipped the pacing for the source's own address); an empty shelf now says which shelf has your books and opens it.
- `whats-new.md` for beta 80 is written. After the next green build and flows: ask the owner for the release.
- Build 52498711712 passed; covers now all load at once (pictures compared), Fold src80 16/16 and set80 34/34, phone src80/ext80/new80/new79 all pass. set80 on the phone size: the AniList sheet kept "Looking in your sources" for over a minute, because searches you tap also stood in the pace for background work. Fixed for the AniList sheet, normal search, global search, later pages of a list and "Find" (InteractiveRateLimitBypass; updates and downloads unchanged).

## READY FOR RELEASE (Dec 29 2026, ~07:20 ET), waiting for the owner's yes
- Build 52506545352 (full, unit tests): passed. Test phone on it: phone src80 16, set80 34, ext80 34, new80 24, new79 17 (second run; in the first one the test's tap missed) = 125 of 125. Fold inside: src80 16, set80 34 = 50 of 50.
- Release = recipe above, with the Library's newest `beta79-test` (only notes changed since that build).
- Beta 81 ideas with pictures: `docs/beta81/IDEAS.md` (Drop with reasons, marks on covers). Nothing built, waiting for the owner's answers.

## RELEASED: beta 80 = r984 (Dec 29 2026, 07:57 ET), beta updater only. Owner's yes: Dec 29 07:23
- Library `friends-reading` = 8606a10, main `feature/atlas-4` = ae13a91e2, tag fenrir-1.1.0-beta.3-r984. Not promoted to everyone.
- Next: beta 81, `docs/beta81/IDEAS.md` with pictures. NOTHING built: the owner still has to say yes to the looks (Drop with tags, marks on covers, Home starts empty with "what / from where / your row") and answer: does Home go empty for people who update too?

## BETA 81: BUILT, READY FOR THE RELEASE (Dec 29 2026), waiting for the owner's yes
- Both parts go out together (owner, 09:20). Full build with unit tests: 52564738571 passed. Test phone on it: new81 25/25 on phone and on Fold inside, src80 16, new80 24. set80 and ext80 failed only where they count on the old mixed Home; switched to it and run again (52573497664, 52573552494).
- Everything decided and why: library docs/beta81/IDEAS.md. New files: MugiAskBook, MugiBookMenu, MugiDropped, MugiDropViews, MugiDroppedScreen, MugiMyHome.
- Release recipe as before; whats-new.md is written; beta-request.txt needs its new line.
- Not tried on a device: real extensions and sites, a real Tsundoku backup, new81 with manga instead of novels.

## RELEASED: beta 81 (Dec 29 2026, 13:16 ET), beta updater only. Owner's yes: Dec 29 12:50
- Library `friends-reading` = 78eaf3e, main `feature/atlas-4` = 422ae582d, tag fenrir-1.1.0-beta.3-r992. Not promoted to everyone. ext80 34/34 and set80 34/34 before it went out.
- Next: beta 82, small: no logo when switching worlds (end of docs/beta81/IDEAS.md). Written, test build only.

## Beta 82: ready, NOT released (Dec 29, 16:50)
- Owner said "Do it" to `docs/beta82/better-look.webp` (whole panel slides, 14:07). Real screens: `docs/beta82/real-screens.webp`.
- Code: `MugiShelfViews.kt` (Panel/Lead/PanelLine, title button), `MugiHomeGlow.kt`, `MugiTabStrip.kt` (one line-up job), `MugiMyHome.kt`, `MugiSourceHome.kt`, `BrowseSourceScreen.kt` (see-through top on Home).
- Full build with unit tests: run 52603073050 passed. Phone: new81 25/25, Fold 24/25, src80 14/15 (both misses are the test's scrolling), logo82 10/10 and its films show no logo.
- Seen, not fixed: after Android closed the app, opening Read shows "Loading your voyage" for a moment with white bars (light-mode test phone).
- To release: needs the owner's clear yes. Then the usual recipe (library -> friends-reading, main -> feature/atlas-4, line "82: ..." in .github/beta-request.txt). whats-new.md is written on feature/beta79-test.

**Newest handoff: `docs/beta84/HANDOFF.md` (Dec 29, 19:05). Start there.**
