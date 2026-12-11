# Smart Book Identification V2 — Claude 3 review

Baseline: tsundoku1.0.0 engine/combined at 2b7b6cb3e3dd32212d32708516c95042773c8575; app engine/combined at 69f5051eabf37f9fd5cf84b544483cfde3b35f19. The actual app pin and newer stabilization should be rechecked before integration. The Plot Intelligence V2 branch is untouched.

## Architecture and safety

Reuse BookMatchRules, MugiBookIdentity, MugiCatalogs, MugiMetadata, tracker IDs and lists, KB exact and existing Story Detective fuzzy retrieval, catalog pacing/cache, and optional novel source plugins. No new service or UI. Candidate schema adds optional synopsis; AniList populates it and it only affects ranking, never verification. Source publication year is read only from an explicit labelled field. Fuzzy title scores are capped below exact matches. Aggregators and KB cannot count as independent providers. Conflicting IDs or years in a cluster block automatic verification. Automatic title-only matching and bulk confirmation of inferred results are disabled; require exact alias, author and two distinct direct catalogs, no competing work or conflicts. Chapter links still use exact IDs or explicit user confirmation. Old inferred cache entries are invalidated by engine version.

Smart Sort stops copying cached answers based solely on identical title; generic novel country does not decide web vs light novel. Search title votes require close title and no similarly ranked rival. Existing manual choices are kept. Its existing verified identity signal now accepts only V2 records. Private books skip resolve, new matching and cache writes; privacy changes during in-flight HTTP, cached source IDs, profile switch and old cached Smart Sort data need device-level review before release.

## Measured standalone ranking regression

Run from repository root with a Kotlin compiler:
```sh
kotlinc app/src/main/java/eu/kanade/presentation/more/BookMatchRules.kt scripts/book-identification-v2/Benchmark.kt -include-runtime -d /tmp/book-identification.jar
java -jar /tmp/book-identification.jar
```
Same 18 fixed hand-authored candidate-pool cases run against the baseline and V2 using Kotlin 2.2.21/JVM. IDs are fixture IDs, not catalog IDs. This is a controlled regression, not independent live-catalog accuracy.
manga typo: expected=1 top=1 verdict=UNSURE
manhwa typo: expected=3 top=null verdict=null
manhua typo: expected=5 top=null verdict=null
manga alias: expected=7 top=7 verdict=STRONG
manhua native: expected=9 top=9 verdict=STRONG
manhwa native: expected=10 top=10 verdict=STRONG
light novel vs manga: expected=12 top=12 verdict=STRONG
web novel alias: expected=13 top=13 verdict=STRONG
author distinguishes: expected=15 top=15 verdict=VERIFIED
independent exact: expected=17 top=17 verdict=VERIFIED
unindexed empty: expected=null top=null verdict=null
unindexed unrelated: expected=null top=null verdict=null
wrong author: expected=null top=null verdict=null
wrong adaptation: expected=null top=null verdict=null
ambiguous same title: expected=null top=21 verdict=UNSURE
wrong edition: expected=null top=23 verdict=UNSURE
aggregator-only: expected=null top=24 verdict=VERIFIED
unindexed near-title: expected=null top=25 verdict=UNSURE
known top1=8/10; automatic correct=7/8; false automatic=1; negative abstention=7/8; total=18
manga typo: expected=1 top=1 verdict=UNSURE
manhwa typo: expected=3 top=3 verdict=UNSURE
manhua typo: expected=5 top=5 verdict=UNSURE
manga alias: expected=7 top=7 verdict=LIKELY
manhua native: expected=9 top=9 verdict=LIKELY
manhwa native: expected=10 top=10 verdict=LIKELY
light novel vs manga: expected=12 top=12 verdict=LIKELY
web novel alias: expected=13 top=13 verdict=LIKELY
author distinguishes: expected=15 top=15 verdict=LIKELY
independent exact: expected=17 top=17 verdict=VERIFIED
unindexed empty: expected=null top=null verdict=null
unindexed unrelated: expected=null top=null verdict=null
wrong author: expected=null top=null verdict=null
wrong adaptation: expected=null top=null verdict=null
ambiguous same title: expected=null top=21 verdict=UNSURE
wrong edition: expected=null top=23 verdict=UNSURE
aggregator-only: expected=null top=24 verdict=LIKELY
unindexed near-title: expected=null top=25 verdict=UNSURE
known top1=10/10; automatic correct=1/1; false automatic=0; negative abstention=8/8; total=18

Known top-1 improved 8/10 to 10/10, false automatic 1 to 0, negative abstention 7/8 to 8/8. Automatic coverage fell to 1/10 known; nine need review. Do not advertise 100% real-world identification. The prior KB probe has 92 confirmed title tasks and excludes nine unindexed works; it must be rerun independently including unindexed and misleading candidates. No live API benchmark or Android build was run here. Review existing tests (especially changed verdict expectations), race guards, actual network throughput and category migration behavior before integration. No merge or release.

## Independent pre-existing query set, offline catalog snapshot (follow-up)

Executed on the unchanged pre-existing 100 title queries from mugiverse-kb's probe-catalogs branch, tools/search_benchmark_data.py, blob e3b48a985524bfed3fe5934802001aa7250d4bba. The bundled titles.json contains 10,189 actual records. No queries were added or dropped. Labels are accepted names and media kinds, not verified unique IDs; unknown-kind records are conservatively not counted as correct. This is an offline catalog comparison, not live catalog or full Android pipeline accuracy. The same actual Kotlin BookMatchRules is used in both runs; candidate retrieval reproduces the exact index and the existing fuzzy trigram fallback (with deterministic tie ordering).

| Kind | Queries | Indexed with matching label + kind | Baseline top 1 | V2 top 1 |
|---|---:|---:|---:|---:|
| Manga | 20 | 20 | 17 | 19 |
| Manhwa | 20 | 16 | 10 | 12 |
| Manhua | 20 | 1 | 1 | 1 |
| Light novel | 20 | 18 | 10 | 14 |
| Web novel | 20 | 0 | 0 | 0 |
| Total | 100 | 55 | 38 | 46 |

Candidate retrieval improved 40/100 to 49/100; top-1 among label-and-kind indexed queries improved 38/55 to 46/55 (69.1% to 83.6%). All-query top-1 is 46%. Of 45 queries without a matching label-and-kind record, baseline abstained from automatic acceptance on 44, V2 on all 45. Baseline automatically accepted 31 (one incorrect under the label/kind criterion), V2 automatically accepted zero, as expected for a single catalog. This does not measure automatic coverage when two independently retrieved catalogs agree. Web novels and manhua need additional coverage, and the benchmark labels must eventually use independent catalog IDs and include obscure works.

Reproduce: obtain the exact existing benchmark file above in a local checkout (do not copy private repository data into this public repository). Run:
```sh
python scripts/book-identification-v2/prepare_catalog_benchmark.py app/src/main/assets/mugi_kb/v1/titles.json /path/to/search_benchmark_data.py /tmp/mugi-catalog
git show 2b7b6cb3e3dd32212d32708516c95042773c8575:app/src/main/java/eu/kanade/presentation/more/BookMatchRules.kt > /tmp/Baseline.kt
kotlinc /tmp/Baseline.kt scripts/book-identification-v2/CatalogBenchmark.kt -include-runtime -d /tmp/catalog-base.jar
java -Xmx1g -jar /tmp/catalog-base.jar /tmp/mugi-catalog/works.tsv /tmp/mugi-catalog/queries.tsv exact
kotlinc app/src/main/java/eu/kanade/presentation/more/BookMatchRules.kt scripts/book-identification-v2/CatalogBenchmark.kt -include-runtime -d /tmp/catalog-v2.jar
java -Xmx1g -jar /tmp/catalog-v2.jar /tmp/mugi-catalog/works.tsv /tmp/mugi-catalog/queries.tsv fuzzy
```

Follow-up guard changes: enforce the 10-request budget even on MangaUpdates detail enrichment; stop further enrichment and skip cache writes when a title becomes private. In-flight requests cannot be recalled and device-level privacy tests remain mandatory. Full Android tests still not executed (no installed SDK).

## Follow-up: normalization and non-AniList catalog preview

Preserve bracketed title content (e.g. [Oshi No Ko]) and edition subtitles; only strip known catalog labels. Penalize mismatching comic origin in ranking without confirming uncertain entries. Trigger bounded fuzzy retrieval when exact records are incompatible with the book format or author, and reserve remaining requests for core providers before alternate-name searches. Empty provider lists no longer crash clustering. The controlled 18-case regression still gives 10/10 known top-1, 1/1 automatic correct, 0 false automatic and 8/8 negative abstentions; three added normalization assertions pass.

Using the same existing 100 queries and the bundled 10,189 records: 49/100 top-1, 50/100 retrieved, 49/55 (89.1%) on matching name-and-kind indexed queries, no automatic acceptances and all 45 unavailable queries abstained. This is a modest but measurable improvement over the previous 46/100.

Separately previewed the 70 non-AniList records from KB's unmerged add-kr-cn-titles branch (titles.json SHA256 d046b61b94096ece09c90fed267fc4cd81dce1ddfbfbe2cb3a606fcc0317cebc), appended in memory to the original bundled works. This is an experimental mixed snapshot, not the complete proposed KB branch. The records themselves are not included or merged here.

| Kind | Bundled top-1 | With 70 preview records |
|---|---:|---:|
| Manga | 19/20 | 19/20 |
| Manhwa | 14/20 | 14/20 |
| Manhua | 1/20 | 3/20 |
| Light novel | 15/20 | 15/20 |
| Web novel | 0/20 | 1/20 |
| Total | 49/100 | 52/100 |

Preview had 59 indexed queries, 52/59 (88.1%) top-1 and 54 retrieved; 0 automatic acceptances, all 41 unavailable queries abstained. Novel subtype labels are collapsed to NOVEL in the identification benchmark and do not validate light-vs-web-novel sorting. The preview confirms catalog expansion is necessary, but the KB must go through its own approval workflow. Android and live catalog tests remain outstanding.

Reproduction: the existing prepare_catalog_benchmark.py now accepts an optional other object in the input snapshot. Append only the 70 other entries locally to the bundled titles.json; do not publish the data or overwrite the app asset. Use the previous command and replace the final argument fuzzy with fuzzy-compatible in the V2 invocation. The standalone runner uses negative surrogate keys only for non-AniList benchmark records. Actual app IDs remain namespaced.

## Follow-up: direct response provenance and live catalog capture

Verification now preserves individual observations when clustering. Two separate direct providers must independently match exact title and format; one must support the local author, and comparable conflicting author/year/format observations block verification. No verification based on a merged list of provider names. Conflicting AniList mappings are flagged rather than silently choosing the first. MangaUpdates decimal API and base-36 link IDs compare equivalently without changing stored IDs. The live Martial Peak response demonstrated these two forms (19455438921 / 8xr9kqx).

MangaBaka now consumes native, romanized and secondary titles in addition to titles[] and retains a bounded synopsis. MangaUpdates search/details also retain bounded synopsis. The ranker already uses synopsis only as supplementary ranking evidence. Cached ID lookups no longer count as title searches; budget reserves core provider searches and charges two units for novel plugin search/details. Up to two author-supported public aliases can be used as hints but never as local evidence. Exact tracker conflicts, stale derived IDs and privacy changes get additional checks. Engine cache version is 6. The 18-case JVM regression passed 10/10 known top-1, 1/1 automatic correct, 0 false automatic, 8/8 negative abstentions, plus 12 normalization/provenance/ID assertions. Full Android tests and parser JUnit test not executed.

### Live public-title benchmark, 2026-12-11

Captured the first 10 manhua and first 10 web novel title queries from the existing independent Atlas labels; no library data or user identifiers were sent. One worker per service with minimum 2.5 seconds pacing, no retries. Both providers answered all 20 queries (40 calls total). Candidate names and format labels, not verified unique IDs, determine correctness. The standalone harness runs production Kotlin ranking but Python mirrors the search response parsing; it does not run the Android parser, detail lookups, plugin calls or full runtime routing. MangaBaka is an aggregator, not independent corroboration. No automatic acceptances because this benchmark supplies no local author.

| Provider | Manhua top1 | Web novel top1 | Total |
|---|---:|---:|---:|
| MangaUpdates | 10/10 | 4/10 | 14/20 |
| MangaBaka | 10/10 | 6/10 | 16/20 |
| Combined | 10/10 | 7/10 | 17/20 |

Previous rules/parser field set and revised rules/expanded fields both scored 17/20 on the same capture. This shows online fallback coverage, not a ranking gain from this particular revision. Raw catalog responses are not committed. Reproduce with:
```sh
python scripts/book-identification-v2/live_catalog_capture.py /path/to/search_benchmark_data.py /tmp/mugi-live.json
python scripts/book-identification-v2/prepare_live_benchmark.py /tmp/mugi-live.json /tmp/live.tsv expanded
kotlinc app/src/main/java/eu/kanade/presentation/more/BookMatchRules.kt scripts/book-identification-v2/LiveBenchmark.kt -include-runtime -d /tmp/live.jar
java -jar /tmp/live.jar /tmp/live.tsv
```
Use original instead of expanded to reproduce prior parser fields and compile the prior BookMatchRules revision for the baseline. Live catalog results can change. Additional independent ID-labelled cases and coverage for obscure web novels remain necessary. No paid services were added. No Android build or device-level privacy/performance validation was performed.

## Follow-up: unmatched web-fiction fallback

Wikidata's public wbsearchentities Action API is now a bounded suggestion-only fallback for non-light novels with no strong title match. A candidate must match the normalized original title exactly, have a valid Q-ID, and explicitly describe web fiction; adaptations, comics and unrelated entities are rejected. No author or canonical work claim is inferred from a search description. Detailed entity lookup returned HTTP 403 during probing and is not used. The source cannot contribute to automatic verification. It does not automatically sort web vs light novels.

The background lookup reserves up to two existing request-budget units, rechecks the private flag and lookup setting before each request, uses the existing pacing/cache, and performs no additional requests on a strong existing match. App cache engine version 7. The standalone 18-case regression and seven additional web-fiction assertions passed. Android/device tests are still required.

Using the same captured 20 public queries and the same MangaUpdates/MangaBaka replies as the prior live benchmark, the expanded harness added public Wikidata search replies. It applies the production pure fallback predicate and candidate rules; the Android network path itself was not run. The probe asked both query variants for all ten web-novel cases, 17/20 Wikidata requests succeeded; runtime stops after a usable result or failure. No raw payloads committed.

| Format | Prior combined | Including web-fiction fallback |
|---|---:|---:|
| Manhua | 10/10 | 10/10 |
| Web novel | 7/10 | 9/10 |
| Total | 17/20 | 19/20 |

Zero automatic acceptances or false automatic matches in both variants (no local authors provided). This is a small, reused title-labelled benchmark, not independent ID-confirmed accuracy or a fresh holdout. The remaining query, A Practical Guide to Evil, produced no usable suggestion; Wikidata requests failed in this capture. No manual gold alias was injected.

Reproduction:
```sh
python scripts/book-identification-v2/capture_web_serial_search.py /tmp/mugi-live.json /tmp/mugi-web-live.json
python scripts/book-identification-v2/prepare_live_benchmark.py /tmp/mugi-web-live.json /tmp/live.tsv expanded
kotlinc app/src/main/java/eu/kanade/presentation/more/BookMatchRules.kt scripts/book-identification-v2/LiveBenchmark.kt -include-runtime -d /tmp/live.jar
java -jar /tmp/live.jar /tmp/live.tsv
```
The search source uses Wikimedia's documented Action API (https://www.wikidata.org/wiki/Wikidata:Data_access). No paid service or bundled catalog changes.

## Practical usability pass

Both existing review styles expose manual correction for ambiguous, source-only and already-linked books. Linked choices are visible rather than disappearing from review; a confirmed catalog title is shown when available. Manual search now uses the offline index before public catalogs, respects the online lookup setting, excludes incompatible novel/comic formats, still allows fixing uncertain guessed origins or previous rejections, and reports unavailable catalogs separately from no result. Explicit URL use is separate from numeric title search (e.g. "86" is no longer treated as a pasted AniList ID by the review screen). The no-match choice clears an older explicit link. No bulk confirmation is shown. Search feedback prevents duplicate taps and shows whether results are offline-only. Privacy changes immediately exclude books and clear transient search fields/results; requests check privacy before and after search. A device-level race audit is still required. No reading progress, library category or tracker writes were added.

The live capture script accepts offset 10 for a held-out query subset. Android compilation and emulator testing are still necessary before the review UX can be considered delivered in the app.

### Additional live query subset

Offset 10 selects the remaining ten manhua and ten web-novel queries in the historical Atlas dataset. All 40 primary catalog requests and 15/20 Wikidata requests succeeded in this capture.

| Format | MangaUpdates | MangaBaka | Combined primary | With fallback |
|---|---:|---:|---:|---:|
| Manhua | 9/10 | 10/10 | 10/10 | 10/10 |
| Web novel | 7/10 | 6/10 | 7/10 | 7/10 |
| Total | 16/20 | 16/20 | 17/20 | 17/20 |

Across both subsets: 34/40 primary, 36/40 with fallback (20/20 manhua, 16/20 web novels). Zero automatic acceptances in these title-only queries. The additional subset contains distinct query cases but some aliases of earlier works: it is not a work-disjoint, independently ID-labelled benchmark. The fallback improved the first subset but not the second. Do not interpret 90% as deployment accuracy.

Catalog calls made by identity now inherit a per-book coroutine access guard. It rechecks the private flag and online setting before queued requests run, before cache access and after fetches, including plugin detail follow-ups. It cannot retract a request already transmitted; device-level concurrency and privacy testing remains required. A branch-only Android unit-test workflow has been added; it has no release or signing steps.

### Standalone compilation prerequisite

Run 48784233934 reached Kotlin compilation but failed exclusively on the inherited BubbleAi and PanelAi unresolved ONNX Runtime imports. The selected engine/combined baseline did not declare the runtime. The standalone branch declares the Android runtime dependency, without altering reader logic. Claude 3 should reconcile this isolated build prerequisite with the app's reviewed dependency when integrating; it is not a dependency of book identification itself.

### Independent category evidence (engine version 8)

Identity's cached category is now populated only for VERIFIED records with at least two distinct direct catalog observations agreeing on the category. Missing origin, aggregator-only agreement, duplicated source observations, conflicting origin, or adaptation disagreement do not supply a category to Smart Sort. Generic NOVEL does not infer light/web subtype. Existing manual category choices are unaffected. This is a stricter evidence gate, not a new automatic move.

Measured 10/10 controlled category/abstention cases using the production pure Kotlin function (four positive, six abstentions):
```sh
kotlinc app/src/main/java/eu/kanade/presentation/more/BookMatchRules.kt scripts/book-identification-v2/CategoryBenchmark.kt -include-runtime -d /tmp/category.jar
java -jar /tmp/category.jar
```
These fixtures are not an independent real-world categorization dataset.

### Background operation guard

Identification waits while the existing reader/search busy signal is active, with no 30-minute bypass. Background work checks the captured profile and lookup preference; catalog access is revoked for the remainder of an operation once its predicate fails. An interrupted partial search is not saved as a definitive result. The same guard covers exact-ID story enrichment, including a final private/profile check before persistence; the target preference file is captured before fetching. Already-transmitted requests cannot be recalled. Device testing of foreground transitions, profile switching and vault races is still required. Manual explicit searches retain their existing opt-in online behavior. CI now queues subsequent branch checks rather than cancelling an ongoing run.

Manual correction now captures the active profile before searching and drops results if the book is no longer visible in that profile. Disabling online lookups during a search discards online results and preserves offline candidates. The category agreement checks are also included in the Android JUnit Jupiter suite; the access-guard test uses the same Jupiter runner as existing tests. These integration tests are pending CI.

### CI memory recovery

Run 48793716987 failed in Kotlin code generation for :embedded with GC overhead limit exceeded / OutOfMemoryError. The root testDebugUnitTest invocation compiled the same large shared reader source tree twice (:app and :embedded). The branch-only workflow now targets :embedded:testDebugUnitTest, which uses the shared production and unit-test source directories actually integrated by MugiVerse; it does not separately verify standalone app packaging. Compilation is serialized, in-process with a heap based on runner RAM, and capped at 8 GiB. Standalone ONNX Runtime is aligned with the inherited embedded module's existing 1.26.0 dependency rather than introducing a divergent version. These changes are build-only; no reader runtime behavior was altered.
