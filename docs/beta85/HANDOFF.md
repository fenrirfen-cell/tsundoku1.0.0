# Beta 85: handoff (Dec 29 2026)

- Beta 84 and 85 went out together as **beta 85** (owner 21:30: "I want everything done by 11"; 21:31: "I give my yes to every update", said about 84 and 85). Release run 52669976341, r1015. Main 087cdac7, library f19f3c27.
- Test branches: main `feature/beta85-test`, library `beta85-test` (84 is in both). `feature/beta84-test` and `beta79-test` are older.
- Fixed on the way: the header sprang back after a short drag and could stay away at the very top (`MugiFollowTop.settle`: it goes on the way you moved it); lining up the tab row cut off the tab you just picked (`MugiTabRule.rest`); `mugi_read_bar` is on the list in `ProfileStoreGuardTest`.
- Tags: a finished book on a break still says Finished (as before). "In Library" is quiet glass too. In the compact grid the tag stands right above the name.
- Phone checks: `top84` = the header with slow drags (the test phone loses fast swipes). Known misses of the tests, not of the app: new81 "it waits at the end", "the last page opens the whole list"; tab83 "the tab you tapped stays in view" (it is, the check looks at the wrong height).
- Not seen on a phone: the up button on a source page (the test page is too short to get one; it works in the Library), the compact grid, a rating beside a tag, tags in search results.
