# Beta 81 ideas (nothing is built)
## Drop a book, with reasons (owner's idea, Dec 29)
Picture: `drop-a-book.webp` (shown Dec 29, waiting for the owner's answer). Book page ⋯ > Drop this book > tags (Slow story, Lost interest, Repetitive, Weak characters, Don't like the art / Hard to read for novels, Bad translation, Updates too slow, Too dark, Bad ending, your own) + note > Dropped shelf with "Pick up".
Open questions: use the reasons in For You? mark as Dropped on AniList (ask each time)?
Keep in mind: private books and the closed Library; keep the place; leave Continue Reading and update checks.

## Marks on covers: In Library, Finished, Caught up, Dropped (owner's idea, Dec 29)
Picture: `finished-marks.webp` (shown Dec 29, waiting for the owner's answer). Finished = the story is complete and every chapter is read (or marked by hand); Caught up = still running and everything so far is read. One mark per cover. Same privacy rule as `mugiShownFavorite`: nothing shown for private books or while the Library is closed.

## Second version after research (Dec 29), picture `drop-and-marks.webp`, waiting for the owner's answer
- "Take a break" next to "Drop it". Tags in the order readers give them (Goodreads survey 2013: slow/boring 46%, weak writing 19%). Bad translation -> offer the other sources that have it; Updates too slow -> "Tell me when it's complete" (check rarely, only the status).
- Marks use the rule the Library already has (`MugiCollections.statusOf`: Finished = all read and the story ended; Caught up = all read, still running). New chapters on a saved book: "3 new". One mark: Dropped > Finished > On a break > N new > Caught up > In Library.
- Same book in another source: only when `MugiBookIdentity` is sure (AniList number) or exactly the same name and type.
- Finished and dropped must be kept in a list of their own (per profile, in the backup), so removing a book, migrating or clearing the database doesn't lose them.
- Only saved books are checked for new chapters, so "Caught up" is only shown for saved books.
- For You: the app can't know if another book is "slow". Honest use: a dropped book is never recommended again and no longer counts as something you like. After several drops with the same genre, ask first.
- Owner Dec 29 07:04: tapping a dropped book should show why without opening it. Picture `why-i-dropped-it.webp` (sheet: reasons, note, date, place; Open book / Pick up at ch. N / Change), on the Dropped shelf and in sources.
- Owner Dec 29 07:06: easier to put a book in Dropped. Picture `drop-quickly.webp`, waiting for the answer: hold a cover > Drop (hold now starts selecting; Select would be the first row), slide left in Continue Reading, "Still reading these?" for books not opened for 2 months (Keep / Break / Drop, can be turned off). Drops right away, then a bar with Undo and tags.
- Owner Dec 29 07:18: the Continue Reading list in `drop-quickly.webp` was WRONG (it's one big card you slide, not a list). `drop-quickly.webp` is replaced by `drop-on-your-screens.webp`, drawn on real screens: hold a cover selects it like today and Drop joins that bar (LibraryBottomActionMenu; Unread moves under More); bar with Undo and tags after it; the red check on the book page opens Move / Take a break / Drop / Remove. "Still reading these?" is out unless the owner wants it.
- "Chapter 57.3 of 82" with a full bar (owner's phone): 82 entries, newest is numbered 57.3 and all are read. Show "Chapter 57.3 · Caught up".

## Dec 29 07:28, owner: "that look ugly" about `drop-on-your-screens.webp` -> new look `drop-new-look.webp` (waiting for the answer)
Hold a cover: it comes forward on a blurred page with Select / Move / Download / Take a break / Drop. Then picture tiles for why. Dropped shelf: a small reason sign on each cover, tap = why, without opening.
## Home starts empty, owner's request Dec 29 07:28 ("automatic empty even when people have plugin or extensions, then an option to pick what goes in"), `home-you-pick.webp` (waiting for the answer)
Replaces "Together / By source" and the automatic mixed Home of beta 80. Rows to pick: the mixed ones, each source's own rows (names from MugiFrontLoad), AniList's rows. Empty for everyone, also people who update (their old Home rows aren't taken along) - confirm this. Tabs stay.
- Dec 29 07:32, owner: "Almost there but need improving and tags for the second one" -> tags added to both pictures (13 drop tags in 3 groups + own tag; Add to Home: filter tags, a row per genre, quick tags on the empty page). Waiting for the answer.
- Dec 29 07:44, owner: confused by "Pick what goes in" -> replaced by two questions, what then from where (`home-you-pick-simple.webp`), waiting for the answer. Also confirmed to the owner: tapping a dropped book anywhere shows the why card first; the book opens only with Open book.
- Dec 29 07:48, owner asked what tapping a source does: a preview with real books, the look (Big cards / Covers / List), then Add to Home; the red tags go back (`home-row-preview.webp`), waiting for the answer.
- Dec 29 08:10, OWNER DECIDED: Home starts empty only for new people and for people who restore a Tsundoku backup. Everyone else keeps their Home. (A MugiVerse backup that has Home rows brings them back.)
- Dec 29 08:10, owner asked how List looks: `home-list-look.webp` (preview, on Home, behind the arrow by day). Waiting for the yes to build.
- Dec 29 08:21, owner: our list moves differently from his Paperback video. TRUE (video 39991: Weeb Central, Mangapill, NovelArchive): the list is COLUMNS OF 4, swipes SIDEWAYS, snaps to a column, and the edge of the next column's covers peeks in on the right. Beta 80 has 5 books standing still. `list-slides.gif` = ours doing the same, on Home and in sources (Look.LIST in MugiShelfViews: LazyRow of columns of 4, snap, up to 20 books). `home-list-look.webp` is replaced for the row itself; the page behind the arrow stays by day. Waiting for the yes.
- Dec 29 08:32, owner: "Almost there", but the next covers must NOT show until you slide. `list-slides.gif` redone: a column fills the whole width (HorizontalPager style, 4 books), small dots under it (picked = red, a bit longer). Waiting for the yes.

## Research before building (owner asked Dec 29 08:34), picture `better-after-research.webp`, waiting for the answer
Changes to the plan:
- Why sheet: 6 reasons + "All reasons and your own" + note; the reason can be skipped (StoryGraph's is optional too). 13 at once was a lot.
- "Pick up again" asks: where you stopped, or chapter 1 (StoryGraph readers ask for this: roadmap "Try again feature for DNF books").
- Sliding list: max 4 pages of 4 plus a "See everything" page (NN/g mobile carousels: last item within 3-4 swipes; dots alone are often missed, a peek is the strong cue, but the owner does not want the peek). So: the first time only, the list moves a little by itself and settles back. Off when the phone's animations are off. Fold inside: two columns side by side.
FOUND IN OUR CODE, must be fixed in beta 81:
1. `MugiBackupData.SETTINGS_STORES` (allow-list) has no `mugi_home`: Home rows are NOT in a MugiVerse backup. Add it (and the store for Dropped/Finished), with a test. An old backup without it must not empty anybody's Home.
2. `SyncChaptersWithSource` ~line 200: a second group's copy of a chapter you already read comes in as unread unless the setting is on (the reader already treats it as on for MugiVerse, ReaderViewModel ~1124). Caught up / Finished / "3 new" would be wrong. Count by chapter NUMBER for the marks (no number: count normally) and don't change people's read marks.
3. `LibraryUpdateJob` has no idea of Dropped / On a break: dropped books must be skipped (no checks, no notifications). On a break: still checked, no notification.
4. `statusOf` calls a CANCELLED series Finished: show "Ended" thinking later; for the mark keep Finished only for completed ones.
