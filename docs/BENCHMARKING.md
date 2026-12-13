# SearchSmart — Benchmarking, Audit & 50K vs 100K Report

## 1. Benchmark Methodology Audit & Verification
- **Environment:** Java `21.0.8` (Oracle Corporation), Windows 11 (`amd64`), 16 processors, max heap ~4.0 GB.
- **Data Structure:** Direct-indexed (`TrieNode[38]`) **Compressed Radix (Patricia) Trie** with zero-allocation pre-boxed `O(P + M)` Top-M candidate lists (`M = 48`) and exact `subtreeTermCount` per node.
- **Verified Timing & Formulas:**
  - Monotonic JVM clock `System.nanoTime()` wraps ONLY the search call; index build times are timed and reported separately.
  - Dead-code elimination prevented via `blackhole` accumulator.
  - Identical 24-query normalized corpus, identical dictionary snapshot, and identical JVM warmup (`5` warmup / `12` measured rounds = `288` samples per engine per scale).
  - Exact candidate-set equivalence (`trie.findExactPrefixCandidates == linearScan`) asserted before timing at every scale (`4k` → `100k`).
  - Median = `sorted[ceil(0.50 * N) - 1]`, P95 = `sorted[ceil(0.95 * N) - 1]`, Throughput = `(N * 1e9) / sum(nanos)`.
  - Relevance (`Precision@5`, `Recall@5`, `MRR`, `NDCG@5`) evaluated strictly separately from latency against [`data/relevance-ground-truth.json`](../data/relevance-ground-truth.json).

---

## 2. Controlled 50K vs 100K Dataset Experiment (Adopted: **100,000 Unique Terms**)

| Metric | 50K Dataset | **100K Dataset (Adopted)** | Outcome |
|---|---:|---:|---|
| Startup Dict + Trie Build | `138 ms + 120 ms` | **`242 ms + 211 ms`** | Still under `0.5s` |
| Index Memory | `16.94 MB` | **`35.99 MB`** (`142,398` Radix nodes) | Compact |
| Linear End-to-End Median | `376.9 µs` | **`1,541.2 µs`** (`1.54 ms`) | Scales `O(N)` |
| Smart Cache Miss Median | `20.0 µs` | **`20.9 µs`** (`O(P + K)` flat!) | **73.7× faster than Linear** (up from `18.8×`) |
| Smart Cache Hit Median | `0.9 µs` | **`2.8 µs`** (`241,166 ops/s`) | **550.4× faster than Linear** |
| Retrieval Scaling @ Max | `157.0×` (50k) | **`396.3×`** (`1,268.3 µs` vs **`3.2 µs`**) | **2.5× larger speedup** |
| Smart Precision@5 / Recall@5 | `0.625 / 0.844` | **`0.650 / 0.885`** | **Higher relevance** |
| Smart MRR / NDCG@5 | `1.000 / 0.896` | **`1.000 / 0.896`** | **Maintained** |

---

## 3. Retrieval Scaling (`4k` → `100k` Unique Terms)

| Unique Terms | Linear Median | Radix Trie Median | Avg Nodes Visited | Median Speedup | Candidate Equivalence |
|---:|---:|---:|---:|---:|:---:|
| 4,137 | `64.0 µs` | **`0.9 µs`** | `4.42` | **`71.1×`** | Verified (`true`) |
| 5,000 | `27.1 µs` | **`0.4 µs`** | `4.42` | **`67.8×`** | Verified (`true`) |
| 10,000 | `44.3 µs` | **`0.5 µs`** | `4.42` | **`88.6×`** | Verified (`true`) |
| 25,000 | `110.0 µs` | **`0.8 µs`** | `4.42` | **`137.5×`** | Verified (`true`) |
| 50,000 | `235.5 µs` | **`1.5 µs`** | `4.67` | **`157.0×`** | Verified (`true`) |
| **100,000** | **`1,268.3 µs`** | **`3.2 µs`** | **`4.75`** | **`396.3×`** | **Verified (`true`)** |
