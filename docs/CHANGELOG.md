# SearchSmart — Central Changelog

All notable changes across sequential team PRs are recorded here.

---

## Member 1 — Malyala Karthik (`feature/karthik-search-foundation`)
- **Date:** 2026-12-12
- **Summary:** Built Java 21 + Spring Boot backend foundation, canonical typed domain models & REST DTOs, deterministic synthetic dataset generator (`12,000` unique normalized terms), single startup `SearchDataStore`, pure naive `LinearSearchEngine`, phrase-aware `TrieIndex`, stateful `IncrementalTrieNavigator`, `SmartSearchEngine` with `SmartSearchIntelligence` SPI, live `MetricsCollector`, core `/api/v1` endpoints, foundation unit/equivalence/API tests, and foundation docs.
- **Files Changed:** `backend/pom.xml`, `backend/src/main/resources/application.yml`, `backend/src/main/java/com/searchsmart/{SearchSmartApplication,config/*,model/*,dto/*,data/*,index/*,engine/*,metrics/*,controller/*,exception/*}`, `backend/src/test/java/com/searchsmart/**`, `docs/{ARCHITECTURE.md,DATA_STRUCTURES.md,API.md,CHANGELOG.md,changelogs/KARTHIK_CHANGELOG.md}`, `.gitignore`.
- **Tests:** Verified via `mvn test` (details recorded in `docs/changelogs/KARTHIK_CHANGELOG.md`).
- **Known Limitations:** Ranking weights, personalisation, relationship graph, LRU cache, typo correction, and intent parameter completion are intentionally deferred to Member 2 (`feature/rahul-smart-intelligence`) via the `SmartSearchIntelligence` SPI.

---

## Member 2 — Rahul (`feature/rahul-smart-intelligence`)
- **Date:** 2026-12-12
- **Summary:** Implemented the complete smart intelligence layer reusing Member 1's shared `SearchDataStore`, dictionary, Trie, and `SmartSearchIntelligence` SPI: single-map shared activity stats (lifetime popularity + time-windowed trending), bounded per-user profiles and history, weighted product relationship graph, exact-prefix ranking with bounded `PriorityQueue` Top-K, user/profileVersion-isolated LRU cache, conditional Levenshtein typo fallback, and intent-aware dynamic budget parameter completion (`best laptop under 8`).
- **Files Changed:** `backend/src/main/java/com/searchsmart/service/intelligence/**`, `backend/src/test/java/com/searchsmart/service/intelligence/**`, `docs/INTELLIGENCE.md`, `docs/changelogs/RAHUL_CHANGELOG.md`, `docs/CHANGELOG.md`.
- **Tests:** Verified via `mvn test` (all 8 intelligence suites + 6 foundation suites).
- **Known Limitations:** Synthetic baseline activity and demo personas are seeded deterministically for demonstration; frontend UI and benchmark visualizations are delivered in Member 3's PR.

---

## Member 3 — Vinay Kumar (`feature/vinay-ui-benchmark-integration`)
- **Date:** 2026-12-12
- **Summary:** Implemented the complete React + TypeScript + Vite frontend (browser-style Naive/Optimised tabs, default 2/3-1/3 split layout, full-screen toggle with prior-layout restore, Change Layout side-by-side comparison mode with one shared search bar and per-engine metrics strips, inline ghost completion, configurable debounce, stale-response cancellation, keyboard controls, and live 1s-polling metrics & benchmark dashboard), fair 1k–100k JVM retrieval/end-to-end/relevance benchmark suite (`BenchmarkRunner`, `BenchmarkController`), raw results under `results/`, dev/smoke scripts, frontend Vitest suite, and final project documentation.
- **Files Changed:** `backend/src/main/java/com/searchsmart/benchmark/**`, `backend/src/test/java/com/searchsmart/benchmark/BenchmarkRunnerTest.java`, `frontend/**`, `data/relevance-ground-truth.json`, `results/**`, `scripts/**`, `README.md`, `docs/{BENCHMARKING.md,TEAM_WORKFLOW.md,TEST_REPORT.md,CHANGELOG.md,changelogs/VINAY_CHANGELOG.md}`.
- **Tests:** Backend `19/19` PASS (`mvn clean test`), Frontend `6/6` PASS (`npm test`), TypeScript production build PASS (`npm run build`), plus live full-stack smoke test (`scripts/smoke-test.ps1`).
- **Known Limitations:** Dashboard uses 1-second HTTP polling (SSE/WebSocket is a future enhancement); relevance ground truth is a small 8-query synthetic evaluation set.
