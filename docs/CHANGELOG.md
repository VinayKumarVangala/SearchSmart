# SearchSmart — Central Changelog

All notable changes across sequential team PRs are recorded here.

---

## Member 1 — Malyala Karthik (`feature/karthik-search-foundation`)
- **Date:** 2026-12-12
- **Summary:** Built Java 21 + Spring Boot backend foundation, canonical typed domain models & REST DTOs, deterministic synthetic dataset generator (`12,000` unique normalized terms), single startup `SearchDataStore`, pure naive `LinearSearchEngine`, phrase-aware `TrieIndex`, stateful `IncrementalTrieNavigator`, `SmartSearchEngine` with `SmartSearchIntelligence` SPI, live `MetricsCollector`, core `/api/v1` endpoints, foundation unit/equivalence/API tests, and foundation docs.
- **Files Changed:** `backend/pom.xml`, `backend/src/main/resources/application.yml`, `backend/src/main/java/com/searchsmart/{SearchSmartApplication,config/*,model/*,dto/*,data/*,index/*,engine/*,metrics/*,controller/*,exception/*}`, `backend/src/test/java/com/searchsmart/**`, `docs/{ARCHITECTURE.md,DATA_STRUCTURES.md,API.md,CHANGELOG.md,changelogs/KARTHIK_CHANGELOG.md}`, `.gitignore`.
- **Tests:** Verified via `mvn test` (details recorded in `docs/changelogs/KARTHIK_CHANGELOG.md`).
- **Known Limitations:** Ranking weights, personalisation, relationship graph, LRU cache, typo correction, and intent parameter completion are intentionally deferred to Member 2 (`feature/rahul-smart-intelligence`) via the `SmartSearchIntelligence` SPI.

## Member 2 — Vinay (`feature/smart-intelligence`)

- Added shared activity statistics, user preferences, weighted relationships, exact-prefix ranking, bounded Top-K selection, and a personalised LRU cache to the smart search engine.
- Added typo fallback and intent-aware budget completions in separate response fields. The existing selection endpoint updates activity and preferences.
- The Java 21 Maven clean test run passed all 21 tests. See [Vinay’s changelog](changelogs/VINAY_CHANGELOG.md) and the [intelligence documentation](INTELLIGENCE.md).
