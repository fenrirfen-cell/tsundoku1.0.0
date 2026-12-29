# HANDOFF: Extensions (beta 80, part C), Dec 28 2026
Branch `beta80-extensions`, made from `beta79-test` (964233b). Code is done, NOT built, NOT released, never run on a phone. Voyage looks the way it did.

## Done
- Extensions = one page, manga and novels together, cards as in `extensions-final-look`: slide left Delete + Add back, slide right Turn off + Undo, top line, Update, sheet behind ⋯, hold to pick several.
- First-time tip (`teach-sliding`), the extension's own page (`extension-page`), all your books from it, Get more (+).
- The Extensions tabs on the Sources page show the same cards, one side each, with the search there.
- Private books are never counted or shown; no numbers and no books while the Library is kept closed.

## Where
- `ui/browse/extension/`: `MugiExtensionRules` (+ test), `MugiExtensionsViewModel`, `MugiExtensionScreens`
- `presentation/browse/`: `MugiExtensionsPage`, `MugiExtensionCard`, `MugiExtensionPage`, `MugiGetMorePage`, `MugiExtensionLook`, `MugiTips`
- Small edits: `ExtensionsScreen.kt` (two things made internal), `ExtensionsTab.kt`, `NovelExtensionsTab.kt`, and 5 lines in `BrowseTab.kt` (MugiSourcesScreen opens the new page). BrowseTab was on neither list: watch it when merging.

## Checked
- 7 rule tests pass. All new files type-check against small hand-written stand-ins for Android and Compose. That is not a real compile: the first build can still find something.

## Different from the page, on purpose
- Delete with no way back (its store doesn't have it) always asks first, also after sliding.
- "Read without history" shows only for extensions, not novel plugins: `GetIncognitoState` doesn't know plugins, so the switch would do nothing.
- "Comics" as a kind isn't there: extensions only say manga or novel.
- Covers: which books comes only from remembered lists, no source is asked. A missing cover picture is fetched once and saved (owner's OK, Dec 28 20:30). A card with nothing remembered has no covers and is lower.
- The settings on its page show their value; tapping opens the settings page the app already has.
- Get more had no picked look: it uses the cards from Dec 24. Show the owner a picture before changing it.
- Not asked for but needed: unknown extensions get a card with Trust and a short warning.

## For the other Claude (files I may not change)
- `MugiProfileData.ALL_SCOPED`: add `"mugi_ext_off"` (which languages Turn off switched off, per profile).
- Settings > How to use isn't made. `MugiTips.again()` is "Show the tips again"; `MugiTips.SLIDE` is the only tip so far. Never list holding Library.
- `GetIncognitoState`: add novel plugins (`JsPlugin.pkgName()`), then take away `if (apk != null)` in `MugiExtensionPage`.
- Open source opens `BrowseSourceScreen` as today; part B's new source page comes in there.

## Try on a phone
Slide both ways, also near the edge (Android's back) and inside the Sources page's tabs; Add back for a plugin and for an extension (it uses the installer picked in Settings, so Android may ask); delete one installed as an Android app; Turn off with several languages, then on; Update from a card; the tip once; large text; TalkBack actions; a closed Library.
