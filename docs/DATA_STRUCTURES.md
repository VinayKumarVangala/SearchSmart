# SearchSmart — Data Structures & Complexity Reference

## 1. Shared Foundation Structures (Member 1 — Malyala Karthik)

### Canonical Dictionary & Lookup Maps (`SearchDataStore`)
- `List<SearchTerm> dictionary`: immutable canonical list sorted by `normalizedText` ascending, containing **12,000 unique normalized searchable strings** (exceeding the 10,000-term requirement).
- `Map<Integer, SearchTerm> termById`: `O(1)` lookup by canonical term ID.
- `Map<Integer, Product> productById`: `O(1)` product metadata lookup for display, deduplication, category/brand ranking, and graph traversal.
- `Map<String, List<Product>> productsByCategory`: `O(1)` category slice lookup for inventory verification.

### Character-Level Prefix Trie (`TrieIndex` & `TrieNode`)
- Indexes every `SearchTerm.normalizedText()` character-by-character, treating ASCII spaces (`' '`) as ordinary transitions so multi-word phrases (`"wireless headphones noise cancelling"`, `"best laptop under 80k"`) are retrieved natively.
- **Insert:** `O(L)` where `L` is term length. Built once at startup.
- **Prefix Lookup:** `O(P + S)` where `P` is query length and `S` is the size of the matching subtree, versus `O(N * L)` for linear scan over `N` dictionary entries.

### Incremental Trie Traversal (`IncrementalTrieNavigator`)
- Maintains a bounded LRU map of per-session traversal states (`Deque<TrieNode> validNodeStack` + `deadEndDepth`).
- **Append character(s):** resumes from top of stack in `O(delta)` instead of restarting at root.
- **Backspace:** pops `validNodeStack` (or decrements `deadEndDepth`) in `O(deleted chars)`.
- **Paste / Replace:** resets stack cleanly to root and traverses fresh.

### Typed Domain Value Objects
All models are strongly typed Java records/classes (`Product`, `SearchTerm`, `SearchIntent`, `SearchCandidate`, `ScoreBreakdown`, `ParameterSuggestion`, `SearchMetrics`, `SearchResponse`, `CatalogSummary`). No generic `Pair` class is used for unrelated fields.

## 2. Smart Intelligence Structures (Member 2 — Rahul)
Documented in `docs/INTELLIGENCE.md` once Member 2's PR is integrated:
- Single shared `ConcurrentHashMap<Integer, SearchStats>` powering both lifetime popularity and recent-window trending.
- Bounded `Deque<Integer>` per-user recent history and preference maps inside `UserProfile`.
- Weighted adjacency list `Map<Integer, List<WeightedEdge>>` for product relationships.
- Bounded `PriorityQueue` for Top-K exact-prefix selection.
- Bounded access-order `LinkedHashMap` LRU cache keyed by `(normalizedQuery, limit, userId, profileVersion)`.
- Levenshtein Edit Distance DP matrix for conditional typo fallback.
