# HANDOFF: Extensions (beta 80, part C), Dec 28 2026
READY, and its code (864ddbb, with every fix below) is ALREADY JOINED into `beta79-test` by the first Claude. Only this page is newer here. Two unpublished test builds passed, checked on a test phone (emulator). NOT released. Voyage looks the way it did.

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
- Build 52441252102 (quick, not published) on `feature/beta80-extensions-test` in Mugiverse: passed. The code in it = 864ddbb; only this page changed since.
- Test phone (`mugi-screens.yml`, only=ext80, run 52445856583), with made-up novel plugins from a little server of its own: 33 of 34 checks pass. The check itself is `ext80_checks` in `.github/scripts/mugi_screens.py`, only on that branch: take it along when joining.
- The one that "fails" is the check, not the app: 26 of 30 slides held, and the other 4 slid an OPEN card the other way, which closes it first on purpose. In the run before, 1 slide of 6 didn't show as open and there was no picture of it; it never happened again.
- The phone found and I fixed: a quick slide could snap shut, the top line hid above the first card, the back button lay over Open source, Get more warned about a permission novel plugins don't need.
- 7 rule tests pass here. Quick builds skip the unit tests, so a full build has to run them after joining.
- NOT tried: real manga extensions (Android's own delete question, several languages, Trust), real sites, TalkBack, large text, the tabs on the Sources page, Fold and tablet sizes, its page while the Library is closed.

## Different from the page, on purpose
- Delete with no way back (its store doesn't have it) always asks first, also after sliding.
- "Read without history" shows only for extensions, not novel plugins: `GetIncognitoState` doesn't know plugins, so the switch would do nothing.
- "Comics" as a kind isn't there: extensions only say manga or novel.
- Covers: which books comes only from remembered lists, no source is asked. A missing cover picture is fetched once and saved (owner's OK, Dec 28 20:30). A card with nothing remembered has no covers and is lower.
- The settings on its page show their value; tapping opens the settings page the app already has.
- Get more had no picked look: it uses the cards from Dec 24. Show the owner a picture before changing it.
- Not asked for but needed: unknown extensions get a card with Trust and a short warning.

- The pictures show the island on these pages. The app has none on any page opened from Home's menu (same in beta 79), so there is none here.

## For the other Claude (files I may not change)
- `MugiProfileData.ALL_SCOPED`: add `"mugi_ext_off"` (which languages Turn off switched off, per profile).
- Settings > How to use isn't made. `MugiTips.again()` is "Show the tips again"; `MugiTips.SLIDE` is the only tip so far. Never list holding Library.
- `GetIncognitoState`: add novel plugins (`JsPlugin.pkgName()`), then take away `if (apk != null)` in `MugiExtensionPage`.
- `SourcePreferencesScreen` (an extension's settings): dark words on the dark page, hardly readable when the phone is in light mode. Only seen on the test phone; that file isn't mine.
- Open source opens `BrowseSourceScreen` as today; part B's new source page comes in there.

## Try on a phone
Slide both ways, also near the edge (Android's back) and inside the Sources page's tabs; Add back for a plugin and for an extension (it uses the installer picked in Settings, so Android may ask); delete one installed as an Android app; Turn off with several languages, then on; Update from a card; the tip once; large text; TalkBack actions; a closed Library.
