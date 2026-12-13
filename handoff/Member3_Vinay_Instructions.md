# Member 3 — Vinay Kumar: UI, Dashboard and Final Integration

**Branch:** `feature/vinay-ui-benchmark-integration`  
**Execution order:** Third PR, after Karthik and Rahul are merged  
**Package:** `SearchSmart_Vinay_Package.zip`

## Before starting
```bash
git checkout main
git pull origin main
git checkout -b feature/vinay-ui-benchmark-integration
```
Start from the latest main containing both earlier PRs. Read the final API contract and verify endpoints before building UI integration.

## Objective
Deliver the complete user-facing SearchSmart experience, live comparison dashboard, benchmark presentation and final system verification.

## Owned work

### Search interface
- React + TypeScript + Vite.
- Browser-style tabs: Naive / Linear and Optimised / Smart.
- Both tabs use the same search component, styling, catalogue and interactions; only API engine differs.
- Suggestions appear beneath the search input.
- Clear distinction between exact-prefix matches, related products, typo corrections and parameter completions.

### Layouts
1. Default: search panel occupies approximately 2/3 width; live dashboard occupies 1/3.
2. Full-screen control expands search experience and restores the previous layout when clicked again.
3. Change layout control switches to equal side-by-side comparison.
4. Comparison mode: Naive left, Optimised right; one shared search bar drives both engines with the same query/user/limit.
5. Each engine has its own bottom metrics strip.
6. Keep a combined dashboard or comparison metrics view.
7. Responsive stacked layout on narrow screens.

### Interaction
- Debounce requests (configurable, initially 120–180 ms).
- Ignore stale responses.
- Up/Down, Enter, Escape, Tab/Right Arrow behaviour.
- Inline ghost completion only for a genuine prefix continuation.
- In comparison mode, both engines receive identical query input.

### Dashboard and evaluation
Show actual metrics:
- current/average/median/P95 latency
- throughput
- candidate count
- terms scanned
- Trie nodes visited
- cache hit/miss and hit rate
- index build time
- dataset unique-term count
- relevance metrics where labelled ground truth exists
- per-engine comparison

Keep startup/index build time separate from per-query latency. Clearly label synthetic data and test environment. Do not claim that smart cache misses always beat linear search.

### Documentation and integration
- final README and run instructions
- UI/API integration guide
- benchmark and relevance methodology
- screenshots for README/PR where available
- frontend and end-to-end tests
- final clean-clone launch verification

## Do not implement
- Do not reimplement search logic in TypeScript.
- Do not fork the Java data structures.
- Do not change the API response contract without coordination.
- Do not overwrite backend files owned by Karthik or Rahul.

## Tests
- tab switching
- same query sent to both engines in comparison mode
- layout toggle
- full-screen enter/exit restores prior layout
- debounce and stale-response behaviour
- keyboard navigation and selection
- separate exact/related/typo/parameter groups
- live metric refresh and correct per-engine attribution
- responsive layout smoke test
- full backend + frontend integration launch

## Suggested commits
```bash
git add <owned-paths>
git commit -m "feat(ui): add naive and optimised search tabs"
git commit -m "feat(ui): add shared-input comparison layout"
git commit -m "feat(ui): add full-screen and layout controls"
git commit -m "feat(dashboard): add live per-engine metrics"
git commit -m "feat(benchmark): add performance and relevance views"
git commit -m "test(integration): verify complete SearchSmart workflow"
git commit -m "docs: finalise setup demo and benchmark instructions"
git push -u origin feature/vinay-ui-benchmark-integration
```
Create the final PR to `main`. Update your own and central changelogs. Merge only after all integration tests pass.
