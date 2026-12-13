# Member 2 — Rahul: Smart Intelligence

**Branch:** `feature/rahul-smart-intelligence`  
**Execution order:** Second PR, after Karthik is merged  
**Package:** `SearchSmart_Rahul_Package.zip`

## Before starting
```bash
git checkout main
git pull origin main
git checkout -b feature/rahul-smart-intelligence
```
Start from the latest merged `main`. Read Karthik's API/model contracts and package manifest. Do not copy an old full-project ZIP over the current repository.

## Objective
Add the smart intelligence layer by reusing Karthik's shared dictionary, product catalogue, Trie, DTOs and application-scoped data store.

## Owned work
1. Shared activity statistics:
   - one map keyed by canonical term/product ID
   - `SearchStats` stores lifetime count, recent-window count, selection count and last activity timestamp
   - popularity derives from lifetime activity; trending derives from recent activity
2. User profiles:
   - recent history with bounded `Deque`
   - category/brand/product preference counts
   - profile version for safe cache invalidation
3. Weighted product relationship graph using adjacency lists.
4. Ranking service with hard exact-prefix eligibility and configurable weights.
5. Top-K selection using bounded `PriorityQueue`.
6. Bounded LRU cache; personalised keys must include user/profile identity/version, or cache generic candidates and rerank.
7. Typo correction fallback, separate from exact-prefix results.
8. Intent-aware parameter autocomplete:
   - parse “best laptop under 8”
   - identify category, budget slot, operator and numeric prefix
   - generate valid strict-prefix completions
   - show flexible alternatives separately
   - rank values using selection frequency, recency and context
   - selection is stronger evidence than merely typing
9. Selection event API integration.
10. Unit/integration tests and intelligence documentation.

## Do not implement
- Do not create another dictionary, Trie, catalogue, or duplicated global popularity/trending maps.
- Do not change shared DTO contracts without coordinating and documenting a backward-compatible change.
- Do not implement frontend UI or benchmark dashboard.

## Important correctness rules
- Graph relationships may influence ranking among exact-prefix matches, but must not silently add non-prefix items to that list.
- Typo matches belong in a separate correction section.
- A numeric completion must be labelled as a strict prefix match only if it begins with the typed numeric prefix. Flexible suggestions belong in a separate group.
- Suggested budgets do not prove products are available at those prices.
- Cache must not leak one user's personalised results to another user.
- Use thread-safe updates for shared counters and profiles.

## Tests
- Lifetime popularity vs recent trending calculations.
- Per-user profile isolation and preference updates.
- Graph edge weighting and candidate eligibility.
- Ranking order and Top-K correctness.
- Cache hit/miss, eviction, invalidation and user separation.
- Typo fallback activation and exact-prefix separation.
- Intent parsing and numeric candidate generation.
- Concurrent activity updates where practical.

## Suggested commits
```bash
git add <owned-paths>
git commit -m "feat(intelligence): add shared activity statistics and trending"
git commit -m "feat(personalization): add user profiles and preference ranking"
git commit -m "feat(graph): add weighted product relationships"
git commit -m "feat(cache): add bounded personalised LRU cache"
git commit -m "feat(search): add typo and parameter completion"
git commit -m "test(intelligence): cover ranking cache and user isolation"
git push -u origin feature/rahul-smart-intelligence
```
Create a PR to `main`. Update your own `CHANGELOG.md` and central changelog. Do not use `git add .` if unrelated changes exist.
