# SearchSmart — System Architecture

## 1. Architectural Overview
SearchSmart uses a single **Java 21 + Spring Boot 3** backend paired with a **React + TypeScript + Vite** frontend. All search data structures, indexing, retrieval, ranking, caching, graph traversal, typo fallback, and intent parameter services run in-memory inside the Spring Boot JVM to eliminate cross-process serialization overhead and guarantee fair algorithmic comparison.

```mermaid
flowchart LR
    UI["React + TypeScript Frontend"] -->|REST JSON /api/v1| CTRL["SearchController"]
    CTRL --> LIN["LinearSearchEngine (Naive)"]
    CTRL --> SMT["SmartSearchEngine (Optimised)"]
    LIN --> STORE["SearchDataStore (Singleton)"]
    SMT --> STORE
    SMT --> INC["IncrementalTrieNavigator"]
    SMT --> SPI["SmartSearchIntelligence SPI"]
    LIN --> MET["MetricsCollector"]
    SMT --> MET
```

## 2. Core Architectural Invariants
1. **Single Application-Scoped Store:** `SearchDataStore` is a Spring singleton initialized once at startup (`@PostConstruct`). Neither the dictionary nor the Trie is ever rebuilt per request.
2. **Shared Dictionary:** Both `LinearSearchEngine` and `TrieIndex` operate over the exact same canonical `List<SearchTerm>` (`>= 10,000` unique normalized terms, default `12,000`).
3. **Strict Engine Separation:** `LinearSearchEngine` performs a genuine `O(N * L)` linear scan with `startsWith` in alphabetical dictionary order and never touches the Trie, LRU cache, relationship graph, ranking weights, or user profiles.
4. **Retrieval Equivalence:** Before smart ranking/deduplication, `LinearSearchEngine.retrieveExactPrefixTerms` and `SmartSearchEngine.retrieveExactPrefixTerms` return identical exact-prefix term sets.
5. **Conflict-Free Extension SPI:** `SmartSearchIntelligence` is the clean Spring extension boundary between Member 1 (Karthik's foundation) and Member 2 (Rahul's intelligence layer). Member 1 ships a `@ConditionalOnMissingBean` fallback; Member 2 drops in `SmartSearchIntelligenceImpl` without modifying Member 1's classes.

## 3. Lifecycle & Concurrency Strategy
| Component | Scope | Concurrency Model |
|---|---|---|
| `SearchDataStore` (dictionary, maps, `TrieIndex`) | Singleton, startup-only | Built once at `@PostConstruct`, effectively immutable for lock-free concurrent reads |
| `IncrementalTrieNavigator` | Singleton, bounded sessions (`max=500`) | Synchronized access-order `LinkedHashMap` with LRU session eviction |
| `MetricsCollector` | Singleton, bounded ring buffer (`2048` samples/engine) | Synchronized per-engine accumulator |
| Activity Stats / User Profiles / LRU Cache (Member 2) | Singleton, bounded | `ConcurrentHashMap`, atomic counters/versions, synchronized LRU map |

## 4. Assumptions & Synthetic Data Disclosure
- All product catalogue rows, search phrases, prices, baseline popularity counts, and seeded demo user profiles are **synthetic** and deterministically generated using seed `20260412` so tests and demos are reproducible.
- Prices are represented in INR (`priceInr`) for realistic Indian e-commerce budget queries such as `"best laptop under 8"`.
