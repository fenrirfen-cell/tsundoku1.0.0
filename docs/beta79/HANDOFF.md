# Handoff: MugiVerse beta 79 (reading side new look)
Read this, then `beta80-home-keep-list.md` (the plan; approved designs, what must not be lost, progress at the end).

- Owner: phone app user, wants short simple replies, mockup before NEW designs, nothing released without a clear yes. Watch their usage.
- Code: branch `beta79-test` in fenrirfen-cell/tsundoku1.0.0 (Library) and `feature/beta79-test` in fenrirfen-cell/Mugiverse (main app; includes all of beta 78, submodule `tsundoku` pinned to the Library branch). The release branches are `friends-reading` and `feature/atlas-4`: do NOT push there without a yes for a release.
- Test build (never published): run workflow `fenrir-build.yml` on `feature/beta79-test` with force=true, beta=true, publish=false. Pictures: workflow `mugi-screens.yml` with run_id=<that build>, only=new79 → branch `mugi-screens-beta79-test-new79` (phone/n*.png, feature_results.txt).
- Release later (after a clear yes): merge Library to `friends-reading`, submodule pointer + code to `feature/atlas-4`, add a line to `.github/beta-request.txt`.
- Private saving: vault/BookPass.kt, Vault.pass; presentation/vault/MugiOnePrivateBook.kt, MugiQuickPrivate.kt; MugiCoverShelf.kt (MugiBookLibraryButton). Must be tested on a device/emulator before any release.
- Colors: components/MugiPick.kt (picked = red outline, main button = white), MugiIslandLook.kt.
