# Beta 86, state of the work

- Built: every settings page as cards, Manga reader and Novel reader pages, Statistics (calendar for "Your days"), the reading card on top of Settings, the Home card (Keep reading, Your week, Off; chosen in Edit Home), 15 theme colors.
- Checked: full build with all unit tests passed (run 52687632640), phone flow `set86` (15 checks). Pictures: branch `mugi-screens-beta86-test-set86` in the main repo.
- After that check: page names get a solid top so scrolled text no longer shows behind them; long explanations are grey; "Week in covers" is called "Your week" in Edit Home.
- Known: in Storage & backup the private-backup texts are not on a card yet.
- Phone check needs books: the flow turns Home to "Together" first, which fills the phone's own list.
- Next: beta 87, real light looks. See NOTES.md.
- RELEASED Dec 30, 2:41 AM New York: r1021 (main 181d3373 on feature/atlas-4, library ab8668f7 on friends-reading). Unit tests passed; phone flow set86 passed 15 of 15 on the same code.
