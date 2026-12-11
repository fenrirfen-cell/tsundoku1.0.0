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
