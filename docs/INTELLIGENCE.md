# SearchSmart — Smart Intelligence Layer (Member 2 — Rahul)

## 1. Shared Data Reuse
All Member 2 intelligence services inject Member 1's singleton `SearchDataStore` and implement the `SmartSearchIntelligence` SPI (`@Service("smartSearchIntelligenceImpl")`), overriding the foundation fallback cleanly without duplicating the dictionary, product catalogue, or Trie.

## 2. Core Intelligence Components

### Shared Activity Statistics (`ActivityStatsService` + `SearchStats`)
- One `ConcurrentHashMap<Integer, SearchStats>` keyed by canonical `termId` backs **both** lifetime popularity (`lifetimeSearchCount + 2.5 * selectionCount`) and recent-window trending (timestamped sliding window of configurable duration, default 60 minutes).
- Baseline demo activity is seeded deterministically and explicitly tagged synthetic.

### Per-User History & Personalisation (`UserProfileService` + `UserProfile`)
- Bounded `Deque<Integer>` (`max = 20`) stores each user's recent selected terms.
- Tracks category, brand, product, and numeric parameter preferences.
- Increments `AtomicLong profileVersion` on every selection so personalised cache entries immediately invalidate.
- Includes seeded synthetic personas (`demo-laptop-pro`, `demo-audio-lover`, `demo-skincare-fan`) alongside neutral `anonymous`.

### Weighted Product Relationship Graph (`RelationshipGraphService`)
- Adjacency list `Map<Integer, List<WeightedEdge>>` built once at startup from `SearchDataStore.getProducts()`.
- Edge weights: `COMPLEMENTARY_ACCESSORY (0.85)`, `SAME_BRAND_ECOSYSTEM (0.72)`, `SIMILAR_CATEGORY (0.55)`.
- Enriches ranking ONLY for candidates that already passed exact-prefix matching, and exposes non-prefix neighbors exclusively in `relatedSuggestions`.

### Exact-Prefix Ranking & Bounded Top-K (`RankingService`)
- Configurable starting weights (`prefix=0.40`, `graph=0.25`, `history=0.20`, `frequency=0.15`, plus `0.05` trending boost). These are tuning parameters, not probabilities.
- Deduplicates candidates by canonical `productId` and selects Top-K via a bounded min-heap `PriorityQueue`.

### Bounded Personalised LRU Cache (`LruSearchCache`)
- Synchronized access-order `LinkedHashMap` bounded by `maxEntries=1000` and `ttlSeconds=300`.
- Keyed by `(normalizedQuery, limit, userId, profileVersion)` to prevent cross-user leakage and stale results after selections.

### Conditional Typo Tolerance (`TypoCorrectionService`)
- Bounded Levenshtein Edit Distance (`maxEditDistance=2`), triggered ONLY when exact-prefix results `< 3` and query length `>= 3`.
- Returned in `typoSuggestions` ("Did you mean?"), never mixed into exact matches.

### Intent-Aware Dynamic Parameter Autocomplete (`IntentParser` + `ParameterSuggestionService`)
- Parses queries such as `"best laptop under 8"` into `SearchIntent(PRODUCT_SEARCH, Laptops, BUDGET, UNDER, "8")`.
- Separates strict numeric-prefix completions (`80k`, `85k`, `88k`) from flexible alternatives (`75k`, `90k`).
- Weights explicit selection (`3.0x`) above mere typing (`0.5x`) and confirms actual catalogue product inventory before setting `inventoryConfirmed=true`.
