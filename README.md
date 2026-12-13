# SearchSmart — Real-Time E-Commerce Autocomplete & Recommendation Engine

**Team:** Malyala Karthik, Rahul, Vinay Kumar  
**Stack:** Java 21 + Spring Boot 3.4.3 (Maven) · React 18 + TypeScript + Vite (npm)  
**Corpus:** **100,000** unique normalized searchable terms across **28 A–Z e-commerce categories** (`2,115` synthetic products, `444` brands)

---

## 1. Problem Statement & Real-World Story
In e-commerce storefronts like **Amazon** and **Flipkart**, users expect relevant product, brand, and phrase suggestions on **every single keystroke**.

- **Why the Naive Approach Fails:** A linear scan checks `term.startsWith(prefix)` across all `N` entries on every keystroke (`O(N · L)`). As the catalog grows from 10k to 100k terms, latency grows linearly into milliseconds.
- **Our Solution (SearchSmart):** We built an interactive side-by-side platform comparing a genuine **Naive Linear Scan** baseline against an **Optimised Direct-Indexed Compressed Radix (Patricia) Trie** with precomputed `O(P + K)` Top-M candidate lists, contextual ranking, per-user personalisation, weighted product relationship graph, user-isolated LRU cache, space+typo recovery, and intent-aware budget autocomplete.

> **Resume Bullet (Real Measured Numbers):**  
> *Built a real-time e-commerce autocomplete engine using an array-backed Compressed Radix Trie in Java 21 & Spring Boot, achieving **0.003 ms (3.2 µs)** prefix lookups and **0.021 ms** ranked cold-miss recommendations across a **100,000-term** catalog — **396× faster** retrieval (**73.7×** end-to-end cold miss, **550×** LRU cache hit) than a linear-scan baseline.*

---

## 2. Algorithm Choice, Complexity & Honest Trade-offs

### Chosen Core Algorithm: Array-Backed Compressed Radix Trie + Precomputed `O(P + K)` Top-M
1. **Direct-Indexed `TrieNode[38]` Array** (`a–z`, `0–9`, `' '`, `'-'` + lazy rare-char fallback): eliminates `Character` boxing and `HashMap` bucket chasing.
2. **Radix / Patricia Path Compression:** collapses single-child chains into `edgeLabel` strings, shrinking `100,000`-term node count by **80%** (from `~726k` standard Trie nodes to **`142,398`** Radix nodes).
3. **Precomputed Per-Node `Top-M` (`M = 48`) + Exact `subtreeTermCount`:** broad 1-character queries (`"s"`, `5,000+` matches) visit **`1` Radix node** instead of traversing thousands of subtree nodes, achieving genuine **`O(P + K)`** retrieval while preserving full `O(P + S)` enumeration for exact equivalence tests.

### Time & Space Complexity

| Approach | Time per Query | Space Complexity | Work at `N = 100,000` |
|---|---|---|---|
| **Naive Linear Scan** | `O(N · L)` | `O(N · L)` (dictionary list only) | `100,000` terms scanned |
| **Standard Trie** *(initial baseline)* | `O(P + S)` (`S` = subtree size) | `O(total chars)` (~`68.8 MB`, `726k` nodes) | `~690` nodes visited |
| **Compressed Radix Trie + Top-M** *(final)* | **`O(P + K)`** (`K ≤ 48` bounded) | **`O(compressed edges + M)`** (`36.0 MB`, `142k` nodes) | **`4.75` nodes visited** |
| **Personalised LRU Cache Hit** | **`O(1)`** average | `O(C)` (`C ≤ 1,000` bounded entries) | **`0` nodes** (`~2.8 µs`) |

### Trade-offs & Tested Edge Cases (Real Engineering Decisions)
1. **Memory vs Speed Trade-off:** The Radix Trie adds `~36 MB` heap overhead and `~205 ms` one-time startup build cost at `100,000` terms in exchange for a **396×** retrieval speedup.
2. **Precomputed Top-M vs Full Personalisation:** Keeping `M = 48` product-diverse candidates per node keeps retrieval `O(P + K)` even for 1-letter prefixes (`"a"`, `"s"`), while still giving `RankingService` enough diversity to re-rank for different user personas (`MRR = 1.000`, `NDCG@5 = 0.896`).
3. **Cold JVM JIT Trap (Tested & Fixed):** Request #1 originally spiked to `15–18 ms` on both engines before HotSpot C2 compiled hot paths; adding a fair startup warmup (`JvmWarmupRunner`) for **both** engines equally (followed by clearing cache & resetting metrics) eliminated cold-JIT bias.
4. **Broken Spaces & Typos (`SAM SNG`, `M I     C S R`, `samsng fridg`):** Naive Linear returns `0` matches; Smart's space-compacted Radix + Damerau-Levenshtein fallback only triggers on zero exact hits (adding `0 µs` overhead to normal queries) and surfaces corrected recommendations directly inline.
5. **Cross-User Cache Leakage:** Prevented by keying `LruSearchCache` on `(normalizedQuery, limit, userId, profileVersion)` — selecting any item bumps `profileVersion`, instantly invalidating stale personalised entries.

---

## 3. Verified Benchmark Results (`4,137` → `100,000` Unique Terms)
Environment: **Java 21.0.8** (Oracle), Windows 11 (`amd64`), 16 CPUs, seed `20260412`, `5` warmup / `12` measured rounds (`288` samples/scale), `System.nanoTime()`, exact candidate equivalence verified (`true`) at every scale.

### Fair Retrieval-Only Scaling
| Unique Terms | Linear Median | Radix Trie Median | Avg Nodes Visited | Median Speedup | Equivalent |
|---:|---:|---:|---:|---:|:---:|
| 4,137 | `64.0 µs` | **`0.9 µs`** | `4.42` | **`71.1×`** | Yes |
| 5,000 | `27.1 µs` | **`0.4 µs`** | `4.42` | **`67.8×`** | Yes |
| 10,000 | `44.3 µs` | **`0.5 µs`** | `4.42` | **`88.6×`** | Yes |
| 25,000 | `110.0 µs` | **`0.8 µs`** | `4.42` | **`137.5×`** | Yes |
| 50,000 | `235.5 µs` | **`1.5 µs`** | `4.67` | **`157.0×`** | Yes |
| **100,000** | **`1,268.3 µs`** | **`3.2 µs`** | **`4.75`** | **`396.3×`** | **Yes** |

### End-to-End Speed & Recommendation Quality (`100,000` Terms)
- **Linear End-to-End:** `1,541.2 µs` (`1.54 ms`) median · `631 ops/s`
- **Smart Cache Miss** *(full Radix Trie + Ranking + Graph + Profile + Intent!)*: **`20.9 µs`** median · `16,250 ops/s` (**`73.7×` faster than Linear**)
- **Smart Cache Hit:** **`2.8 µs`** median · **`241,166 ops/s`** (**`550.4×` faster than Linear**)
- **Relevance (8 Labelled Queries):** Precision@5 **`0.650`** (vs Linear `0.525`) · Recall@5 **`0.885`** (vs `0.573`) · MRR **`1.000`** (vs `0.688`) · NDCG@5 **`0.896`** (vs `0.658`)

*(Raw artifacts: [`results/benchmark-results.json`](results/benchmark-results.json), [`results/retrieval-scaling.csv`](results/retrieval-scaling.csv), [`results/baseline-50k-before.json`](results/baseline-50k-before.json).)*

---

## 4. Application Screenshot
> Capture a screenshot of the Side-by-Side Comparison view (`http://localhost:5173`) showing `100,000` unique terms and `Retrieval Speedup` and save it at `docs/screenshots/searchsmart-comparison.png` to display directly in GitHub:
> `![SearchSmart Side-by-Side Comparison](docs/screenshots/searchsmart-comparison.png)`

---

## 5. Setup, Run & Deployment Instructions

### Local Quick Start
**Prerequisites:** Java 21 LTS, Maven 3.9+, Node.js 20+ & npm.

```bash
# Terminal 1 — Backend (http://localhost:8080)
cd backend
mvn clean spring-boot:run

# Terminal 2 — Frontend (http://localhost:5173)
cd frontend
npm install
npm run dev
```
Or on Windows PowerShell: `.\scripts\start-dev.ps1`

### Running Tests
```bash
# Backend (19/19 JUnit 5 tests + benchmark export)
cd backend && mvn clean test

# Frontend (6/6 Vitest + React Testing Library tests + production build)
cd frontend && npm test && npm run build
```

### Free-Tier Deployment Guide
- **Backend (Railway / Render):** Deploy `backend/` using `mvn clean package -DskipTests` and start command `java -jar target/searchsmart-backend-1.0.0.jar --server.port=$PORT`.
- **Frontend (Vercel / Netlify):** Deploy `frontend/` (`npm run build`, output `dist/`), and add a rewrite/proxy rule forwarding `/api/*` to your deployed backend URL (plus add your Vercel URL to `searchsmart.cors.allowed-origins`).
- **Demo Backup:** Record a 3-minute screen capture of the Side-by-Side Comparison demo (`milk`, `SAM SNG`, `M I     C S R`, `best laptop under 8`, and `Benchmarks → Run Suite`) before the expo.

---

## 6. Documentation Map
- [`docs/SIMPLE_DSA_AND_FEATURES_GUIDE.md`](docs/SIMPLE_DSA_AND_FEATURES_GUIDE.md) — **Plain-English guide to every data structure & all 16 features**
- [`docs/EXPO_PRESENTATION_WALKTHROUGH.md`](docs/EXPO_PRESENTATION_WALKTHROUGH.md) — **10-Minute Expo script for all 3 teammates (speakers + live operator)**
- [`docs/INTERVIEW_QA_PREP.md`](docs/INTERVIEW_QA_PREP.md) — **Answers to the 3 official interview questions + 10 deep follow-ups**
- [`docs/BENCHMARKING.md`](docs/BENCHMARKING.md) — Benchmark methodology audit, 50K vs 100K experiment, and relevance report
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) · [`docs/DATA_STRUCTURES.md`](docs/DATA_STRUCTURES.md) · [`docs/INTELLIGENCE.md`](docs/INTELLIGENCE.md) · [`docs/API.md`](docs/API.md) · [`docs/TEST_REPORT.md`](docs/TEST_REPORT.md) · [`docs/TEAM_WORKFLOW.md`](docs/TEAM_WORKFLOW.md)
