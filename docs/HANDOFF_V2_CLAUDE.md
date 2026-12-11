# Handoff — Plot Intelligence V2 + Smart Book ID V2 (Claude session, Dec 11 2026)

Repo: fenrirfen-cell/tsundoku1.0.0. ChatGPT built both V2 branches; this session reviewed them and continued.
Nothing here is merged into nuvio-embed / engine/combined, no Mugiverse submodule bump, no release.

## Branches
| Branch | What | State |
|---|---|---|
| `engine/plot-intelligence-v2` | ChatGPT's Plot V2 (untouched by me) | CI green; held-out plot top-1 1/10 |
| `engine/book-identification-v2` | ChatGPT's Book ID V2 (untouched by me) | CI green (run 48799114308: :embedded unit tests, 845 passed, 0 failed) |
| `claude/plot-v2` | Plot V2 + my changes (below) | see "Results" |
| `claude/v2-combined` | `claude/plot-v2` merged with `engine/book-identification-v2`; 3 small conflicts resolved (keep both `popularity` and `synopsis`/`observations`; AniList asks for both; plugin details keep the cancellation rethrow **and** the identity access guard) | CI green (Book ID workflow, unit tests) |

## My changes on claude/plot-v2
1. **AniList pacing bug fixed** — `MugiDiscovery.post` used its own lane (`graphql.anilist.co`, 2.1 s) beside `MugiCatalogs` (`anilist`, 2.4 s). Combined, plot search could exceed AniList's ~30 req/min, and one 429 pauses that lane for 60 s (later calls in the same search return nothing). Now one shared lane. Note: Discovery calls are now paced at 2.4 s too.
2. **Request outcome counters** (`MugiCatalogs.outcomes()`, in memory, counts only) written into benchmark diagnostics: `<host>:ok / :429 / :fail / :paused / :timeout`.
3. **Opt-in device-local plot index** — `MugiPlotIndex.kt` + `PlotIndex.java` (BM25 over tokens, the ranker's concepts and paraphrase classes). ~8,000 most popular non-adult AniList works, built on the phone only, public data only, off by default (`mugi_plot_index_settings` / `mugi_plot_index_enabled`). Details in docs/PLOT_INTELLIGENCE_V2.md (Claude section).
4. CI: builds the index on the emulator, reruns the same dev (10) and earlier held-out (20) sets, plus a **fresh 20-case set** excluding both earlier samples' works.
5. Tests: ProfileStoreGuardTest lists the two plot-index stores as phone-wide public data; ranker pool cap 80 → 120.

## Status (implemented / integrated / tested / complete)
- Pacing fix: implemented, compiled, unit tests pass, emulator-tested (see Results). Not integrated, not on a phone.
- Plot index: implemented, compiled, unit tests pass, emulator-tested (see Results). **No UI toggle** (owner approval needed). Not integrated, not on a phone; memory/battery during the one-time ~13-minute build not measured.
- Book ID V2: implemented by ChatGPT, unit-tested in CI. Not integrated, no emulator/device run.
- Nothing is fully completed.

## Results
Run 48807223967 (fd5dcb6, emulator, no plugins/keys; index built on the emulator):
| Set | Plot top-1 | Plot top-5 | Plot p50 | Title top-1 | Title p50 |
|---|---|---|---|---|---|
| Earlier held-out 20 — ChatGPT baseline (runs 48794074479 / 48799117118) | 1/10 | 1/10 | ~20 s | 7/10 | ~11 s |
| Earlier held-out 20 — with index | 3/10 | 4/10 | 38.8 s | 7/10 | 15.4 s |
| **Fresh 20 (first time seen)** — with index | **4/10** | **6/10** | 38.5 s | 8/10 | 15.4 s |
| Dev 10 — with index | 2/5 | 3/5 | 38.6 s | 4/5 | 15.4 s |
Accuracy rose but latency got worse. Cause: the index build stopped at 200/320 pages (4,998 works) after one failed request, so every case restarted the build in the background, competing with the search for AniList's lane. Fixed in the next commit: the build yields while any plot search runs, retries a failed page twice (30 s / 60 s, past the 429 pause), and diagnostics record index load time. Re-measure before drawing latency conclusions. Small samples; not population accuracy.

Run 48817841773 (250d6c5): same accuracy (fresh plot 4/10 top-1, 6/10 top-5; earlier held-out 3/10, 4/10), title latency back to baseline (11.6 s), plot p50 32.7 s. The index again stopped at 4,998 works: **AniList stops paging a sorted list at 5,000 results**, so the "incomplete" index kept restarting its build.
Run 48829102820 (c4fcff9): the index is now fetched as four lists (JP manga 3,000 / KR 2,000 / CN 1,500 / novels 1,500) and completed (7,965 works, 320/320 requests OK, ~20 min on the emulator). But **every plot case hit the 60 s test timeout** (titles were fine): building the in-memory index from 8,000 real-length synopses was too slow on the emulator (profiled: ~3 s on a desktop JVM, dominated by re-normalizing the concept dictionary for every synopsis).
Fix (next commit): concept aliases normalized once; single-pass tokenizing; each synopsis's search terms are computed once at download time and stored (cache format v2, old caches are rebuilt). Desktop JVM: index build 3.1 s → 0.17 s with identical results; standalone fixtures unchanged (15/15, 14/16, index 13/15 top-30). Needs a new emulator run to confirm accuracy and latency.

## Owner-approved follow-ups (Dec 11, on claude/v2-combined, CI run 48859012076 green)
- **Book ID — your tracker list as second witness** (`BookMatchRules.listCorroborated`): a book is confirmed automatically when ONE direct catalog record and the SAME work (same id, clustered by id) in your own tracker list both have the exact title, the catalog supplies the matching author, and there are no rivals, conflicts, version or year differences. Books already linked to a tracker were and still are confirmed by exact id. Engine 9 rechecks books in review. Smart Sort's category still needs two direct catalogs (unchanged). Tested: new JUnit test (list+catalog verified; catalog alone, list alone, no author, rival → not verified); ChatGPT's 18-case regression unchanged (10/10, 0 false automatic).
- **Plot index UI**: one-time offer under Story Detective plot results ("Get better plot matches" — Download / Not now), and an "Offline plot index" switch in Explore (shows download % / ready; off deletes it). Downloads only on Wi-Fi/unmetered and pause while reading or searching. Uses existing A2Panel/A2Button/A2Switch components. Compiled, not screenshot-checked, not on a phone. Not yet in claude/plot-v2 (emulator benchmark branch) — only claude/v2-combined.

## Owner decisions pending (resolved)
- Plot index: approve a Settings → Data sources switch ("Offline plot index, ~8 MB, downloads public synopses once")?
- Book ID V2: auto-confirmation now needs two independent catalogs agreeing; in ChatGPT's own 18-case fixture automatic coverage fell from 7/10 to 1/10 (the rest go to manual review, and Smart Sort waits for verified books). Accept, or allow one catalog + matching tracker link?

## Integration notes (for Claude 1 / Claude 2)
- `claude/plot-v2` conflicts with `feature/chapter-ending` in MugiExpedition.kt, atlas2/Atlas2Expedition.kt, atlas2/Atlas2Model.kt (newer Story Detective work) — reconcile, don't overwrite.
- Both V2 branches started from `engine/combined` (2b7b6cb), which isn't in `nuvio-embed` yet.
- Standalone builds need the ONNX Runtime 1.26.0 line in app/build.gradle.kts (same as :embedded); the app build already gets it via :embedded.
- BookMatchRules.kt:202 has a non-exhaustive `when` over `Character.UnicodeBlock?` (warning today).

## Next steps
1. Read the Results section; if the index clearly helps, ask the owner about the toggle, then add it.
2. Real-device check on the Galaxy Z Fold 8: first plot search after enabling (index load time), memory, reading while the index builds.
3. Book ID V2: emulator/device privacy and profile-switch checks (listed in scripts/book-identification-v2/README.md).
