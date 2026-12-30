# Beta 84: handoff (written Dec 29 2026, 19:05 New York time)

For the Claude who takes over. Everything is on GitHub. Read this first, then the end of `docs/beta81/IDEAS.md` (every decision of the owner, in order).

## The owner
- GitHub `fenrirfen-cell`, on the Claude Android app. Short, simple, phone-sized replies. He writes quickly, with typos.
- New designs: show a picture first, on screens that look like his real app. He says yes, then you build.
- **Nothing is released, published or promoted without his own clear yes for that release.** Test builds that aren't published are fine without asking. Beta 84 has NO release yes yet.
- Never mention "hold Library" (the Private Library) in tips. His own screenshots and videos show his Library: don't put them in these public repos.

## Where things are
- Main app: `fenrirfen-cell/Mugiverse`. Release branch `feature/atlas-4` (a push there builds AND PUBLISHES a beta). Test branch `feature/beta79-test`.
- Reading side: `fenrirfen-cell/tsundoku1.0.0`, submodule `tsundoku`. Release branch `friends-reading`. Test branch `beta79-test` (this file).
- Released: beta 82 = r1000, beta 83 = r1004 (tags on covers; main 5ab8dc33d, library 4cb9cffb). "Latest for everyone" is r186 and stays that way.
- Scripts: `docs/beta84/tools` (their paths are from the old workspace: `/home/claude/mugiverse` = main repo, `/home/claude/beta79/library` = this repo; change them to yours). `testbuild.sh "words"` pushes both test branches and starts a build that is never published (`QUICK=true` skips the unit tests); `shots.sh <flow> '["phone"]'` runs the test phone on the build whose id is in /tmp/run; `get1.sh <flow>` fetches the pictures (branch `mugi-screens-beta79-test-<flow>`).
- `testbuild.sh` also puts in `main-changes/FriendsWiring.kt`: that file is already in the test branch, so with a fresh clone leave that line out.

## Beta 84: all of it is written and pushed, none of it seen on a phone yet
1. **Header goes away while you scroll down** on Home, AniList and every source, back at the top or with the up button. `presentation/browse/MugiFollowTop.kt`, `MugiReadHome.kt`, `BrowseSourceScreen.kt` (the bar now stands above the list, not in the Scaffold), `HomeScreen.kt` (the Library's own follow bar only listens on the Library).
2. **End of the Library**: no empty screen under the last book (`LazyLibraryGrid.kt` islandPad, `LibraryList.kt`).
3. **Up button**: the title comes in on the way up (`ToTopHost.going` in `ReturnToTop.kt`).
4. **Clear glass island**: `mugiFrostedGlass(clear, soft)` and `mugiClearIsland()` in `MugiReadClearWater.kt`. Android 11 and older keep the dark bar.
5. **Glass slider**: `MugiIslandGlass.kt` (Dark, Smoky, Frosted, Soft, Clear, Crystal clear, and anything in between; starts on Clear), sheet `MugiIslandGlassSheet.kt`, in Settings > Appearance & layout > Island glass.
6. **Pull down to refresh** on Home, AniList, source pages and their lists: `MugiPull` in `MugiFollowTop.kt`, `MugiMyRows.refresh`, `MugiDiscoverBooks.fresh`.
7. **Top of a source**: no "Online v" line, only the dot; words when something is wrong.
8. **Story without the site's star line** (Comix): `storyOf` in `MugiShelfViews.kt`.
9. **Tab row stays where it is** when you tap a source, and the picked one is in view: `TabRow` in `MugiReadHome.kt`, `MugiTabStrip(widths)`.
New unit tests: MugiFollowTopTest, MugiIslandGlassTest, MugiBriefTest (stories). They have not run yet (quick builds skip them).

## What is left, in this order
1. Test build **run 52641919550** (main repo, `feature/beta79-test`) has all nine. It was still building at 19:05; items 5 to 9 had never been compiled before, so expect possible compile errors. Fix, build again.
2. Phone check: `cp /tmp/run_84 /tmp/run` (or put the build's id in /tmp/run), then flow **tab83**. Look at the pictures yourself:
   - t0..t4 the tab row sliding (fine before; very quick slides in the test move little because that phone is slow)
   - h1..h5 a source: header away, back with the up button and by hand; h6..h8 the same on Home
   - h9_library_end: the last row stops just above the bar; `up.mp4`: one smooth move to the top
   - h10, h11 (+ mp4): pulling down shows the ring and asks the site again
   - h11b, h11c: after tapping a tab further along, the row stays and that tab is in view
   - h13..h15: the slider and four of its looks; in all pictures: is the clear island readable over covers?
   An older check, run 52640562630, has only items 1 to 4.
   Then flow `new81` once more (Home rows, tags, tabs, dropping): 26 or 27 checks should pass. Known misses of the test itself, not of the app: "it waits at the end" and src80 "Recommended" (it doesn't scroll far enough).
3. Full build with unit tests: `QUICK=false`.
4. `whats-new.md` in the main repo (test branch): it still has beta 83's text. At most 4 short points.
5. Show the owner real screens and ask, in a paragraph of its own: "Do you want me to release beta 84 now?" Wait for his yes.
6. Release, after that yes:
   - push the tested library commit to `friends-reading` (fast-forward)
   - new main commit with parent = the tip of `feature/atlas-4`, tree = the tested main commit, minus `.github/scripts/__pycache__`, `tsundoku` pointing to that library commit, and one new line at the end of `.github/beta-request.txt`: `84: <what is in it> (2026-12-30)`. Check with `git diff --stat` that only beta 84's changes are in it
   - push it to `feature/atlas-4`: builds and publishes in about 30 minutes
   - check the new prerelease has 2 files and "latest" is still r186, then tell him. GitHub lists r1000 and up below r992; that's only the list, the app compares numbers.

## Known, not fixed
- After Android closed the app, opening Read shows "Loading your voyage" for a moment, with white bars on a light-mode phone.
- The drawing of the glass had edges that bend the picture; the app only has a thin shine. He was told.
- The Watch side has its own island; only the Read side is clear.
- A book has the same tag in another source only when the name is exactly the same.
