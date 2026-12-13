# Member 3 Changelog — Vinay Kumar

**Branch:** `feature/vinay-ui-benchmark-integration`  
**Scope:** React + TypeScript + Vite UI, Default 2/3-1/3 & Side-by-Side Comparison Layouts, Full-Screen Toggle, Live Metrics Dashboard, Fair Benchmark & Relevance Suite, Final Integration & Docs

## 2026-12-12
- **Features Implemented:**
  - `BenchmarkRunner` & `BenchmarkController`: fair retrieval-only scaling benchmark (1k, 5k, 10k, 25k, 50k, 100k unique terms) with JVM warmup, end-to-end cache miss vs hit benchmark, labelled relevance evaluation (`Precision@5`, `Recall@5`, `MRR`, `NDCG@5`), and CSV/JSON artifact export under `results/`.
  - Complete React + TypeScript + Vite frontend (`frontend/`):
    - Default 2/3 search panel + 1/3 live dashboard with browser-style `Naive / Linear Search` and `Optimised / Smart Search` tabs.
    - Full-screen toggle expanding search panel and restoring the exact prior layout on second click.
    - `Change layout` toggle switching to equal side-by-side comparison mode with one centrally aligned shared search bar driving both engines simultaneously via `/api/v1/search/compare`.
    - Compact bottom metrics strip per engine, inline ghost completion (only on genuine prefix match), configurable debounce (150ms default), `AbortController` stale-response cancellation, and full keyboard navigation (`↑/↓/Enter/Escape/Tab/→`).
    - Visually separated exact-prefix matches, strict vs flexible budget completions (with catalogue inventory confirmation), Edit-Distance "Did you mean?" typo suggestions, and Product Graph related recommendations.
    - Live dashboard polling `/api/v1/metrics/snapshot` every 1s plus interactive Benchmarks & Relevance tab.
  - Scripts (`scripts/start-dev.ps1`, `scripts/smoke-test.ps1`), ground-truth dataset (`data/relevance-ground-truth.json`), final `README.md`, `docs/BENCHMARKING.md`, `docs/TEAM_WORKFLOW.md`, and `docs/TEST_REPORT.md`.
- **Tests Executed:** Backend `mvn test` (including `BenchmarkRunnerTest`), Frontend `npm test` (Vitest + React Testing Library), Frontend production build `npm run build`, and live full-stack smoke test (`scripts/smoke-test.ps1`).
- **Known Issues:** None.
