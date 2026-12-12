# Member 2 Changelog — Vinay

**Branch:** `feature/smart-intelligence`
**Scope:** Shared Activity Statistics & Trending, User Profiles, Relationship Graph, Ranking & Top-K PriorityQueue, Personalised LRU Cache, Typo Correction, Intent-Aware Budget Parameter Autocomplete

## 2026-12-12
- **Features Implemented:**
  - `SearchStats` + `ActivityStatsService`: single shared `ConcurrentHashMap<Integer, SearchStats>` computing both lifetime popularity and sliding-window trending.
  - `UserProfile`, `ParameterPreference`, `UserProfileService`: bounded `Deque` recent history, category/brand/product/parameter preferences, `profileVersion`, synthetic demo personas.
  - `WeightedEdge` + `RelationshipGraphService`: startup adjacency-list graph providing contextual ranking boost and strictly separated `relatedSuggestions`.
  - `RankingService`: hard exact-prefix eligibility guard, configurable `0.40/0.25/0.20/0.15` weights, product deduplication, bounded `PriorityQueue` Top-K selection, transparent `ScoreBreakdown`.
  - `LruSearchCache`: bounded access-order `LinkedHashMap` with TTL and `(normalizedQuery, limit, userId, profileVersion)` isolation.
  - `TypoCorrectionService`: conditional Levenshtein Edit Distance fallback triggered only when exact results are insufficient.
  - `IntentParser` + `ParameterSuggestionService`: parses budget queries like `"best laptop under 8"`, separates strict vs flexible budget completions, weights selection > typed, verifies catalogue inventory.
  - `SmartSearchIntelligenceImpl`: plugs into Member 1's `SmartSearchIntelligence` SPI cleanly with zero edits to Member 1 files.
- **Verification:** `mvn -B -f backend/pom.xml clean test` on Java 21 passed all 21 tests across 14 suites. Regression coverage includes concurrent activity updates, out-of-order recent events, and profile changes during cache population.
